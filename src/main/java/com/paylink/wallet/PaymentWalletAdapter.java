package com.paylink.wallet;

import java.math.BigDecimal;
import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.sql.Timestamp;
import java.time.Clock;
import java.util.HexFormat;
import java.util.List;
import java.util.Objects;
import java.util.UUID;

import com.paylink.contracts.audit.AuditPort;
import com.paylink.contracts.audit.AuditRecordCommand;
import com.paylink.contracts.common.Money;
import com.paylink.contracts.wallet.AgentCashTransferPort;
import com.paylink.contracts.wallet.CaptureFundsCommand;
import com.paylink.contracts.wallet.HoldFundsCommand;
import com.paylink.contracts.wallet.HoldResult;
import com.paylink.contracts.wallet.ReleaseFundsCommand;
import com.paylink.contracts.wallet.WalletBalance;
import com.paylink.contracts.wallet.WalletPort;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.jdbc.core.ConnectionCallback;
import org.springframework.stereotype.Repository;
import org.springframework.transaction.annotation.Transactional;

@Repository
@Transactional
public class PaymentWalletAdapter implements WalletPort, AgentCashTransferPort {

	private final JdbcTemplate jdbc;
	private final Clock clock;
	private final AuditPort audit;
	private final boolean h2;

	public PaymentWalletAdapter(JdbcTemplate jdbc, Clock clock, AuditPort audit) {
		this.jdbc = jdbc;
		this.clock = clock;
		this.audit = Objects.requireNonNull(audit);
		this.h2 = Boolean.TRUE.equals(jdbc.execute((ConnectionCallback<Boolean>) connection ->
				"H2".equalsIgnoreCase(connection.getMetaData().getDatabaseProductName())));
	}

	@Override
	@Transactional(readOnly = true)
	public WalletBalance balanceOf(UUID accountId) {
		Objects.requireNonNull(accountId, "accountId must not be null");
		String ownerId = accountId.toString();
		return new WalletBalance(
				accountId,
				Money.of(balance(ownerId, "AVAILABLE")),
				Money.of(balance(ownerId, "HELD")));
	}

	@Override
	public HoldResult hold(HoldFundsCommand command) {
		Objects.requireNonNull(command, "command must not be null");
		requireOperationId(command.operationId());
		validateMoney(command.amount(), "hold amount", false);
		PaymentData payment = payment(command.paymentId());
		String accountId = command.accountId().toString();
		if (!payment.ownerId().equals(accountId)) {
			throw new IllegalArgumentException("Payment does not belong to the requested wallet");
		}
		String fingerprint = fingerprint("HOLD", accountId, command.amount().amount().toPlainString());
		if (operationApplied(command.operationId(), command.paymentId(), "HOLD", fingerprint)) {
			return heldResult(command.operationId());
		}
		lockWallets(List.of(accountId));
		if (operationApplied(command.operationId(), command.paymentId(), "HOLD", fingerprint)) {
			return heldResult(command.operationId());
		}
		if (balance(accountId, "AVAILABLE").compareTo(command.amount().amount()) < 0) {
			return HoldResult.rejected("Insufficient available funds");
		}
		if (!beginOperation(command.operationId(), command.paymentId(), "HOLD", fingerprint)) {
			return heldResult(command.operationId());
		}
		writeLedger(accountId, payment.paymentReference(), "AVAILABLE", command.amount().amount().negate(),
				command.operationId(), command.accountId(), command.paymentId());
		writeLedger(accountId, payment.paymentReference(), "HELD", command.amount().amount(),
				command.operationId(), command.accountId(), command.paymentId());
		return heldResult(command.operationId());
	}

	@Override
	public void capture(CaptureFundsCommand command) {
		Objects.requireNonNull(command, "command must not be null");
		requireOperationId(command.operationId());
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
		String fingerprint = fingerprint("CAPTURE", command.billAmount().amount().toPlainString(),
				command.feeAmount().amount().toPlainString(),
				commission.amount().toPlainString(), String.valueOf(command.agentAccountId()));
		if (operationApplied(command.operationId(), command.paymentId(), "CAPTURE", fingerprint)) {
			return;
		}
		String ownerId = payment.ownerId();
		if (command.agentAccountId() != null && commission.amount().signum() > 0) {
			ensureWallet(command.agentAccountId().toString());
			lockWallets(List.of(ownerId, command.agentAccountId().toString()));
		} else {
			lockWallets(List.of(ownerId));
		}
		if (operationApplied(command.operationId(), command.paymentId(), "CAPTURE", fingerprint)) {
			return;
		}
		if (paymentBalance(ownerId, payment.paymentReference(), "HELD").compareTo(payment.totalAmount()) < 0) {
			throw new IllegalStateException("Payment hold is missing or incomplete");
		}
		if (!beginOperation(command.operationId(), command.paymentId(), "CAPTURE", fingerprint)) {
			return;
		}
		writeLedger(ownerId, payment.paymentReference(), "HELD", payment.totalAmount().negate(),
				command.operationId(), null, command.paymentId());
		writeFinancialEntry(command, "BILLER_SETTLEMENT", null, command.billAmount().amount());
		BigDecimal retainedFee = command.feeAmount().amount().subtract(commission.amount());
		writeFinancialEntry(command, "PAYLINK_FEE_INCOME", null, retainedFee);
		if (commission.amount().signum() > 0) {
			String agentId = command.agentAccountId().toString();
			writeFinancialEntry(command, "AGENT_COMMISSION", command.agentAccountId(), commission.amount());
			writeLedger(agentId, payment.paymentReference(), "AVAILABLE", commission.amount(),
					command.operationId(), null, command.paymentId());
		}
	}

	@Override
	public void release(ReleaseFundsCommand command) {
		Objects.requireNonNull(command, "command must not be null");
		requireOperationId(command.operationId());
		PaymentData payment = payment(command.paymentId());
		String fingerprint = fingerprint("RELEASE", payment.totalAmount().toPlainString());
		if (operationApplied(command.operationId(), command.paymentId(), "RELEASE", fingerprint)) {
			return;
		}
		lockWallets(List.of(payment.ownerId()));
		if (operationApplied(command.operationId(), command.paymentId(), "RELEASE", fingerprint)) {
			return;
		}
		if (paymentBalance(payment.ownerId(), payment.paymentReference(), "HELD")
				.compareTo(payment.totalAmount()) < 0) {
			throw new IllegalStateException("Payment hold is missing or incomplete");
		}
		if (!beginOperation(command.operationId(), command.paymentId(), "RELEASE", fingerprint)) {
			return;
		}
		writeLedger(payment.ownerId(), payment.paymentReference(), "HELD", payment.totalAmount().negate(),
				command.operationId(), null, command.paymentId());
		writeLedger(payment.ownerId(), payment.paymentReference(), "AVAILABLE", payment.totalAmount(),
				command.operationId(), null, command.paymentId());
	}

	@Override
	public void transferAgentCash(UUID agentAccountId, UUID customerAccountId, Money amount, String operationId) {
		Objects.requireNonNull(agentAccountId, "agentAccountId must not be null");
		Objects.requireNonNull(customerAccountId, "customerAccountId must not be null");
		validateMoney(amount, "cash transfer amount", false);
		if (operationId == null || operationId.isBlank()) {
			throw new IllegalArgumentException("operationId must not be blank");
		}
		if (agentAccountId.equals(customerAccountId)) {
			throw new IllegalArgumentException("Agent and customer wallets must be different");
		}
		String agentId = agentAccountId.toString();
		String customerId = customerAccountId.toString();
		String fingerprint = fingerprint("AGENT_CASH_TRANSFER", agentId, customerId,
				amount.amount().toPlainString());
		if (operationApplied(operationId, null, "AGENT_CASH_TRANSFER", fingerprint)) {
			return;
		}
		ensureWallet(agentId);
		ensureWallet(customerId);
		lockWallets(List.of(agentId, customerId));
		if (operationApplied(operationId, null, "AGENT_CASH_TRANSFER", fingerprint)) {
			return;
		}
		if (balance(agentId, "AVAILABLE").compareTo(amount.amount()) < 0) {
			throw new InsufficientAgentFundsException();
		}
		if (!beginOperation(operationId, null, "AGENT_CASH_TRANSFER", fingerprint)) {
			return;
		}
		writeLedger(agentId, null, "AVAILABLE", amount.amount().negate(), operationId, agentAccountId, null);
		writeLedger(customerId, null, "AVAILABLE", amount.amount(), operationId, agentAccountId, null);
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

	private boolean operationApplied(String operationId, UUID paymentId, String type, String requestFingerprint) {
		var operations = jdbc.query("""
				SELECT payment_id, operation_type, request_fingerprint
				FROM payment_wallet_operation WHERE operation_id = ?
				""", (result, row) -> new OperationData(
					result.getObject(1, UUID.class), result.getString(2), result.getString(3)), operationId);
		if (operations.isEmpty()) {
			return false;
		}
		OperationData operation = operations.getFirst();
		if (!Objects.equals(operation.paymentId(), paymentId)
				|| !operation.type().equals(type)
				|| !operation.requestFingerprint().equals(requestFingerprint)) {
			throw new IllegalArgumentException("Wallet operation ID was reused with different arguments");
		}
		return true;
	}

	private PaymentData payment(UUID paymentId) {
		Objects.requireNonNull(paymentId, "paymentId must not be null");
		return jdbc.queryForObject("""
				SELECT payment_reference, owner_id, total_amount
				FROM payment_record WHERE payment_id = ?
				""", (result, row) -> new PaymentData(
					result.getString(1), result.getString(2), result.getBigDecimal(3)), paymentId);
	}

	private void writeLedger(String ownerId, String paymentReference, String bucket, BigDecimal amount,
			String operationId, UUID actorId, UUID paymentId) {
		UUID entryId = UUID.randomUUID();
		var now = clock.instant();
		jdbc.update("""
				INSERT INTO payment_ledger_entry
				(entry_id, owner_id, payment_reference, bucket, amount, created_at, operation_id)
				VALUES (?, ?, ?, ?, ?, ?, ?)
				""", entryId, ownerId, paymentReference, bucket, amount,
				Timestamp.from(now), operationId);
		audit.record(new AuditRecordCommand(actorId, paymentId, "WALLET_LEDGER_ENTRY",
				"Ledger " + entryId + "; wallet " + ownerId + "; bucket " + bucket + "; amount " + amount,
				now, "wallet-ledger:" + entryId));
	}

	private void writeFinancialEntry(CaptureFundsCommand command, String entryType, UUID accountId,
			BigDecimal amount) {
		UUID entryId = UUID.randomUUID();
		var now = clock.instant();
		jdbc.update("""
				INSERT INTO payment_financial_entry
				(entry_id, payment_id, operation_id, entry_type, account_id, amount, created_at)
				VALUES (?, ?, ?, ?, ?, ?, ?)
				""", entryId, command.paymentId(), command.operationId(), entryType, accountId,
				amount, Timestamp.from(now));
		audit.record(new AuditRecordCommand(null, command.paymentId(), "PAYMENT_FINANCIAL_ENTRY",
				"Entry " + entryId + "; type " + entryType + "; account " + accountId + "; amount " + amount,
				now, "payment-financial:" + entryId));
	}

	private BigDecimal balance(String ownerId, String bucket) {
		return jdbc.queryForObject("""
				SELECT COALESCE(SUM(amount), 0) FROM payment_ledger_entry
				WHERE owner_id = ? AND bucket = ?
				""", BigDecimal.class, ownerId, bucket);
	}

	private BigDecimal paymentBalance(String ownerId, String paymentReference, String bucket) {
		return jdbc.queryForObject("""
				SELECT COALESCE(SUM(amount), 0) FROM payment_ledger_entry
				WHERE owner_id = ? AND payment_reference = ? AND bucket = ?
				""", BigDecimal.class, ownerId, paymentReference, bucket);
	}

	private void ensureWallet(String ownerId) {
		String sql = h2
				? "MERGE INTO payment_wallet (owner_id) KEY (owner_id) VALUES (?)"
				: "INSERT INTO payment_wallet (owner_id) VALUES (?) ON CONFLICT (owner_id) DO NOTHING";
		jdbc.update(sql, ownerId);
	}

	private void lockWallets(List<String> ownerIds) {
		for (String ownerId : ownerIds.stream().distinct().sorted().toList()) {
			ensureWallet(ownerId);
			jdbc.query("SELECT owner_id FROM payment_wallet WHERE owner_id = ? FOR UPDATE",
					(result, row) -> result.getString(1), ownerId);
		}
	}

	private HoldResult heldResult(String operationId) {
		return new HoldResult(UUID.nameUUIDFromBytes(operationId.getBytes(StandardCharsets.UTF_8)), true, null);
	}

	private void validateMoney(Money amount, String name, boolean zeroAllowed) {
		Objects.requireNonNull(amount, name + " must not be null");
		if (amount.amount().signum() < 0 || (!zeroAllowed && amount.amount().signum() == 0)) {
			throw new IllegalArgumentException(name + " must be " + (zeroAllowed ? "non-negative" : "positive"));
		}
	}

	private void requireOperationId(String operationId) {
		if (operationId == null || operationId.isBlank()) {
			throw new IllegalArgumentException("operationId must not be blank");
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

	private record PaymentData(String paymentReference, String ownerId, BigDecimal totalAmount) { }

	private record OperationData(UUID paymentId, String type, String requestFingerprint) { }
}
