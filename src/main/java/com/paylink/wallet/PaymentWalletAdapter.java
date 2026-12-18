package com.paylink.wallet;

import java.math.BigDecimal;
import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.sql.Timestamp;
import java.time.Clock;
import java.util.ArrayList;
import java.util.HexFormat;
import java.util.List;
import java.util.Objects;
import java.util.UUID;

import com.paylink.contracts.common.Money;
import com.paylink.contracts.ledger.LedgerBucket;
import com.paylink.contracts.ledger.LedgerEntryPosting;
import com.paylink.contracts.ledger.LedgerEntryType;
import com.paylink.contracts.ledger.LedgerPort;
import com.paylink.contracts.ledger.LedgerPostingCommand;
import com.paylink.contracts.ledger.LedgerQueryPort;
import com.paylink.contracts.wallet.AgentCashTransferPort;
import com.paylink.contracts.wallet.CardAuthorizationPort;
import com.paylink.contracts.wallet.CaptureFundsCommand;
import com.paylink.contracts.wallet.HoldFundsCommand;
import com.paylink.contracts.wallet.HoldResult;
import com.paylink.contracts.wallet.ReleaseFundsCommand;
import com.paylink.contracts.wallet.WalletBalance;
import com.paylink.contracts.wallet.WalletPort;
import com.paylink.contracts.wallet.WalletQueryPort;
import com.paylink.contracts.wallet.WalletTopUpPort;
import com.paylink.wallet.application.WalletDirectory;
import com.paylink.wallet.application.WalletNotFoundException;
import com.paylink.wallet.domain.Wallet;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.jdbc.core.ConnectionCallback;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Repository;
import org.springframework.transaction.annotation.Transactional;

@Repository
@Transactional
public class PaymentWalletAdapter implements WalletPort, AgentCashTransferPort, WalletTopUpPort {
	private final JdbcTemplate jdbc;
	private final Clock clock;
	private final WalletProvisioningAdapter walletProvisioner;
	private final WalletDirectory wallets;
	private final WalletQueryPort walletQueries;
	private final LedgerQueryPort ledgerQueries;
	private final LedgerPort ledger;
	private final CardAuthorizationPort cardAuthorizer;
	private final boolean h2;

	@Autowired
	public PaymentWalletAdapter(JdbcTemplate jdbc, Clock clock,
			WalletProvisioningAdapter walletProvisioner, WalletDirectory wallets,
			WalletQueryPort walletQueries, LedgerQueryPort ledgerQueries, LedgerPort ledger,
			CardAuthorizationPort cardAuthorizer) {
		this.jdbc = jdbc;
		this.clock = clock;
		this.walletProvisioner = walletProvisioner;
		this.wallets = wallets;
		this.walletQueries = walletQueries;
		this.ledgerQueries = ledgerQueries;
		this.ledger = ledger;
		this.cardAuthorizer = cardAuthorizer;
		this.h2 = Boolean.TRUE.equals(jdbc.execute((ConnectionCallback<Boolean>) connection ->
				"H2".equalsIgnoreCase(connection.getMetaData().getDatabaseProductName())));
	}

	@Override
	@Transactional(readOnly = true)
	public WalletBalance balanceOf(UUID accountId) {
		return walletQueries.balanceOf(accountId);
	}

	@Override
	public void topUp(UUID accountId, Money amount, String paymentToken, String operationId) {
		Objects.requireNonNull(accountId, "accountId must not be null");
		validateMoney(amount, "top-up amount", false);
		requireOperationId(operationId);
		if (paymentToken == null || paymentToken.isBlank() || paymentToken.length() > 255) {
			throw new IllegalArgumentException("A valid payment token is required");
		}
		walletProvisioner.validateActiveAccount(accountId);
		Wallet wallet = wallet(accountId);
		String fingerprint = fingerprint("TOP_UP", wallet.id().toString(),
				amount.amount().toPlainString(), paymentToken);
		if (operationApplied(operationId, null, "TOP_UP", fingerprint)) {
			return;
		}
		var authorization = cardAuthorizer.authorize(paymentToken, amount, operationId);
		if (authorization == null || !authorization.approved()) {
			throw new CardAuthorizationDeclinedException();
		}
		lockWallets(List.of(wallet));
		if (operationApplied(operationId, null, "TOP_UP", fingerprint)) {
			return;
		}
		if (!beginOperation(operationId, null, "TOP_UP", fingerprint)) {
			return;
		}
		ledger.post(new LedgerPostingCommand(accountId, null, operationId,
				"Card top-up " + authorization.authorizationReference(), List.of(
						posting(wallet.id(), null, LedgerBucket.AVAILABLE,
								amount.amount(), LedgerEntryType.TOP_UP))));
	}

	@Override
	public HoldResult hold(HoldFundsCommand command) {
		Objects.requireNonNull(command, "command must not be null");
		validateMoney(command.amount(), "hold amount", false);
		PaymentData payment = payment(command.paymentId());
		if (!payment.ownerAccountId().equals(command.accountId())) {
			throw new IllegalArgumentException("Payment does not belong to the requested wallet");
		}
		if (payment.totalAmount().compareTo(command.amount().amount()) != 0) {
			throw new IllegalArgumentException("Hold amount must match the payment total");
		}
		Wallet wallet = wallet(command.accountId());
		String fingerprint = fingerprint("HOLD", wallet.id().toString(),
				command.amount().amount().toPlainString());
		String legacyFingerprint = fingerprint("HOLD", command.accountId().toString(),
				command.amount().amount().toPlainString());
		if (operationApplied(command.operationId(), command.paymentId(), "HOLD", fingerprint, legacyFingerprint)) {
			return heldResult(command.paymentId());
		}
		lockWallets(List.of(wallet));
		if (operationApplied(command.operationId(), command.paymentId(), "HOLD", fingerprint, legacyFingerprint)) {
			return heldResult(command.paymentId());
		}
		if (ledgerQueries.balanceOf(wallet.id()).available().amount()
				.compareTo(command.amount().amount()) < 0) {
			return HoldResult.rejected("Insufficient available funds");
		}
		registerPaymentReference(command.paymentId());
		if (!beginOperation(command.operationId(), command.paymentId(), "HOLD", fingerprint)) {
			return heldResult(command.paymentId());
		}
		UUID holdId = holdId(command.paymentId() + ":hold");
		ledger.post(new LedgerPostingCommand(command.accountId(), command.paymentId(),
				command.operationId(), "Payment funds held", List.of(
						posting(wallet.id(), holdId, LedgerBucket.AVAILABLE,
								command.amount().amount().negate(), LedgerEntryType.HOLD),
						posting(wallet.id(), holdId, LedgerBucket.HELD,
								command.amount().amount(), LedgerEntryType.HOLD))));
		return heldResult(command.paymentId());
	}

	@Override
	public void capture(CaptureFundsCommand command) {
		Objects.requireNonNull(command, "command must not be null");
		validateMoney(command.billAmount(), "bill amount", false);
		validateMoney(command.feeAmount(), "fee amount", true);
		Money commission = command.agentCommission() == null
				? Money.of(BigDecimal.ZERO) : command.agentCommission();
		validateMoney(commission, "agent commission", true);
		if (commission.amount().compareTo(command.feeAmount().amount()) > 0) {
			throw new IllegalArgumentException("agent commission cannot exceed the fee");
		}
		PaymentData payment = payment(command.paymentId());
		BigDecimal captureTotal = command.billAmount().amount().add(command.feeAmount().amount());
		if (payment.totalAmount().compareTo(captureTotal) != 0) {
			throw new IllegalArgumentException("captured bill and fee must equal the held quote total");
		}
		BigDecimal retainedFee = command.feeAmount().amount().subtract(commission.amount());
		String fingerprint = fingerprint("CAPTURE", command.billAmount().amount().toPlainString(),
				command.feeAmount().amount().toPlainString(), commission.amount().toPlainString(),
				String.valueOf(command.agentAccountId()));
		if (operationApplied(command.operationId(), command.paymentId(), "CAPTURE", fingerprint)) {
			return;
		}
		Wallet payer = wallet(payment.ownerAccountId());
		List<Wallet> locked = new ArrayList<>();
		locked.add(payer);
		Wallet agent = null;
		if (command.agentAccountId() != null && commission.amount().signum() > 0) {
			walletProvisioner.openWallet(command.agentAccountId());
			agent = wallet(command.agentAccountId());
			locked.add(agent);
		}
		Wallet billerClearing = walletProvisioner.openSystemWallet("BILLER_CLEARING");
		Wallet revenue = retainedFee.signum() > 0
				? walletProvisioner.openSystemWallet("PAYLINK_REVENUE") : null;
		// These system-wallet entries are credits only. Locking their shared rows would serialize
		// unrelated captures; debit/held balances still require the payer and agent locks above.
		lockWallets(locked);
		if (operationApplied(command.operationId(), command.paymentId(), "CAPTURE", fingerprint)) {
			return;
		}
		UUID holdId = holdId(command.paymentId() + ":hold");
		if (ledgerQueries.balanceOfPayment(payer.id(), command.paymentId(), LedgerBucket.HELD)
				.amount().compareTo(payment.totalAmount()) < 0) {
			throw new IllegalStateException("Payment hold is missing or incomplete");
		}
		if (!beginOperation(command.operationId(), command.paymentId(), "CAPTURE", fingerprint)) {
			return;
		}
		List<LedgerEntryPosting> entries = new ArrayList<>();
		entries.add(posting(payer.id(), holdId, LedgerBucket.HELD,
				payment.totalAmount().negate(), LedgerEntryType.CAPTURE));
		entries.add(posting(billerClearing.id(), holdId, LedgerBucket.AVAILABLE,
				command.billAmount().amount(), LedgerEntryType.BILLER_SETTLEMENT));
		if (retainedFee.signum() > 0) {
			entries.add(posting(revenue.id(), holdId, LedgerBucket.AVAILABLE,
					retainedFee, LedgerEntryType.PAYLINK_FEE_INCOME));
		}
		if (agent != null) {
			entries.add(posting(agent.id(), holdId, LedgerBucket.AVAILABLE,
					commission.amount(), LedgerEntryType.AGENT_COMMISSION));
		}
		ledger.post(new LedgerPostingCommand(payment.ownerAccountId(), command.paymentId(),
				command.operationId(), "Payment captured", entries));
	}

	@Override
	public void release(ReleaseFundsCommand command) {
		Objects.requireNonNull(command, "command must not be null");
		PaymentData payment = payment(command.paymentId());
		Wallet wallet = wallet(payment.ownerAccountId());
		String fingerprint = fingerprint("RELEASE", payment.totalAmount().toPlainString(),
				command.reason());
		String legacyFingerprint = fingerprint("RELEASE", payment.totalAmount().toPlainString());
		if (operationApplied(command.operationId(), command.paymentId(), "RELEASE", fingerprint, legacyFingerprint)) {
			return;
		}
		lockWallets(List.of(wallet));
		if (operationApplied(command.operationId(), command.paymentId(), "RELEASE", fingerprint, legacyFingerprint)) {
			return;
		}
		if (ledgerQueries.balanceOfPayment(wallet.id(), command.paymentId(), LedgerBucket.HELD)
				.amount().compareTo(payment.totalAmount()) < 0) {
			throw new IllegalStateException("Payment hold is missing or incomplete");
		}
		if (!beginOperation(command.operationId(), command.paymentId(), "RELEASE", fingerprint)) {
			return;
		}
		UUID holdId = holdId(command.paymentId() + ":hold");
		ledger.post(new LedgerPostingCommand(payment.ownerAccountId(), command.paymentId(),
				command.operationId(), command.reason(), List.of(
						posting(wallet.id(), holdId, LedgerBucket.HELD,
								payment.totalAmount().negate(), LedgerEntryType.RELEASE),
						posting(wallet.id(), holdId, LedgerBucket.AVAILABLE,
								payment.totalAmount(), LedgerEntryType.RELEASE))));
	}

	@Override
	public void transferAgentCash(UUID agentAccountId, UUID customerAccountId, Money amount,
			String operationId) {
		Objects.requireNonNull(agentAccountId, "agentAccountId must not be null");
		Objects.requireNonNull(customerAccountId, "customerAccountId must not be null");
		validateMoney(amount, "cash transfer amount", false);
		requireOperationId(operationId);
		if (agentAccountId.equals(customerAccountId)) {
			throw new IllegalArgumentException("Agent and customer wallets must be different");
		}
		walletProvisioner.validateActiveAccount(agentAccountId);
		walletProvisioner.validateActiveAccount(customerAccountId);
		String fingerprint = fingerprint("AGENT_CASH_TRANSFER", agentAccountId.toString(),
				customerAccountId.toString(), amount.amount().toPlainString());
		if (operationApplied(operationId, null, "AGENT_CASH_TRANSFER", fingerprint)) {
			return;
		}
		walletProvisioner.openWallet(agentAccountId);
		walletProvisioner.openWallet(customerAccountId);
		Wallet agent = wallet(agentAccountId);
		Wallet customer = wallet(customerAccountId);
		lockWallets(List.of(agent, customer));
		if (operationApplied(operationId, null, "AGENT_CASH_TRANSFER", fingerprint)) {
			return;
		}
		if (ledgerQueries.balanceOf(agent.id()).available().amount().compareTo(amount.amount()) < 0) {
			throw new InsufficientAgentFundsException();
		}
		if (!beginOperation(operationId, null, "AGENT_CASH_TRANSFER", fingerprint)) {
			return;
		}
		ledger.post(new LedgerPostingCommand(agentAccountId, null, operationId,
				"Agent cash transfer", List.of(
						posting(agent.id(), null, LedgerBucket.AVAILABLE,
								amount.amount().negate(), LedgerEntryType.AGENT_CASH_TRANSFER),
						posting(customer.id(), null, LedgerBucket.AVAILABLE,
								amount.amount(), LedgerEntryType.AGENT_CASH_TRANSFER))));
	}

	private boolean beginOperation(String operationId, UUID paymentId, String type, String requestFingerprint) {
		String sql = h2 ? """
				INSERT INTO payment_wallet_operation (operation_id, payment_id, operation_type,
				request_fingerprint, created_at) VALUES (?, ?, ?, ?, ?)
				""" : """
				INSERT INTO payment_wallet_operation (operation_id, payment_id, operation_type,
				request_fingerprint, created_at) VALUES (?, ?, ?, ?, ?) ON CONFLICT (operation_id) DO NOTHING
				""";
		if (jdbc.update(sql, operationId, paymentId, type, requestFingerprint,
				Timestamp.from(clock.instant())) == 1) {
			return true;
		}
		operationApplied(operationId, paymentId, type, requestFingerprint);
		return false;
	}

	private boolean operationApplied(String operationId, UUID paymentId, String type,
			String requestFingerprint) {
		return operationApplied(operationId, paymentId, type, requestFingerprint, null);
	}

	private boolean operationApplied(String operationId, UUID paymentId, String type,
			String requestFingerprint, String legacyFingerprint) {
		var operations = jdbc.query("""
				SELECT payment_id, operation_type, request_fingerprint
				FROM payment_wallet_operation WHERE operation_id = ?
				""", (result, row) -> new OperationData(
					result.getObject(1, UUID.class), result.getString(2), result.getString(3)), operationId);
		if (operations.isEmpty()) {
			return false;
		}
		OperationData operation = operations.getFirst();
		boolean sameFingerprint = operation.requestFingerprint().equals(requestFingerprint);
		if (!sameFingerprint && legacyFingerprint != null
				&& operation.requestFingerprint().equals(legacyFingerprint)) {
			sameFingerprint = Boolean.TRUE.equals(jdbc.queryForObject(
					"SELECT EXISTS (SELECT 1 FROM payment_ledger_entry WHERE operation_id = ?)",
					Boolean.class, operationId));
		}
		if (!Objects.equals(operation.paymentId(), paymentId)
				|| !operation.type().equals(type) || !sameFingerprint) {
			throw new IllegalArgumentException("Wallet operation ID was reused with different arguments");
		}
		return true;
	}

	private PaymentData payment(UUID paymentId) {
		Objects.requireNonNull(paymentId, "paymentId must not be null");
		var current = jdbc.query("""
				SELECT payment_reference, COALESCE(agent_id, account_id), bill_amount + fee_amount
				FROM payment_execution WHERE payment_id = ?
				""", (result, row) -> new PaymentData(result.getString(1),
					result.getObject(2, UUID.class), result.getBigDecimal(3)), paymentId);
		if (!current.isEmpty()) {
			return current.getFirst();
		}
		return jdbc.queryForObject("""
				SELECT payment_reference, owner_id, total_amount
				FROM payment_record WHERE payment_id = ?
				""", (result, row) -> new PaymentData(result.getString(1),
					UUID.fromString(result.getString(2)), result.getBigDecimal(3)), paymentId);
	}

	private void registerPaymentReference(UUID paymentId) {
		if (h2) {
			jdbc.update("MERGE INTO wallet_payment_reference (payment_id) KEY (payment_id) VALUES (?)", paymentId);
		} else {
			jdbc.update("INSERT INTO wallet_payment_reference (payment_id) VALUES (?) ON CONFLICT DO NOTHING", paymentId);
		}
	}

	private Wallet wallet(UUID accountId) {
		return wallets.findByAccountId(accountId).orElseThrow(() -> new WalletNotFoundException(accountId));
	}

	private void lockWallets(List<Wallet> walletsToLock) {
		walletsToLock.stream().map(Wallet::id).distinct().sorted().forEach(walletId -> {
			var found = jdbc.query("SELECT wallet_id FROM wallet WHERE wallet_id = ? FOR UPDATE",
					(result, row) -> result.getObject(1, UUID.class), walletId);
			if (found.isEmpty()) {
				throw new WalletNotFoundException(walletId);
			}
		});
	}

	private LedgerEntryPosting posting(UUID walletId, UUID holdId, LedgerBucket bucket,
			BigDecimal amount, LedgerEntryType type) {
		return new LedgerEntryPosting(walletId, holdId, bucket, amount, type);
	}

	private HoldResult heldResult(UUID paymentId) {
		return new HoldResult(holdId(paymentId + ":hold"), true, null);
	}

	private UUID holdId(String operationId) {
		return UUID.nameUUIDFromBytes(operationId.getBytes(StandardCharsets.UTF_8));
	}

	private void validateMoney(Money amount, String name, boolean zeroAllowed) {
		Objects.requireNonNull(amount, name + " must not be null");
		if (amount.amount().signum() < 0 || (!zeroAllowed && amount.amount().signum() == 0)) {
			throw new IllegalArgumentException(name + " must be " + (zeroAllowed ? "non-negative" : "positive"));
		}
	}

	private void requireOperationId(String operationId) {
		if (operationId == null || operationId.isBlank() || operationId.length() > 255) {
			throw new IllegalArgumentException("operationId must contain between 1 and 255 characters");
		}
	}

	private String fingerprint(String... values) {
		try {
			String input = String.join("|", values);
			return HexFormat.of().formatHex(MessageDigest.getInstance("SHA-256")
					.digest(input.getBytes(StandardCharsets.UTF_8)));
		} catch (NoSuchAlgorithmException exception) {
			throw new IllegalStateException("SHA-256 unavailable", exception);
		}
	}

	private record PaymentData(String paymentReference, UUID ownerAccountId, BigDecimal totalAmount) { }

	private record OperationData(UUID paymentId, String type, String requestFingerprint) { }
}
