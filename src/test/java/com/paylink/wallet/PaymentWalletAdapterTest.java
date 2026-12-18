package com.paylink.wallet;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import java.math.BigDecimal;
import java.sql.Timestamp;
import java.time.Instant;
import java.util.UUID;

import com.paylink.contracts.common.Money;
import com.paylink.contracts.account.AccountPort;
import com.paylink.contracts.account.AccountSnapshot;
import com.paylink.contracts.account.AccountStatus;
import com.paylink.contracts.account.AccountType;
import com.paylink.contracts.account.VerificationLevel;
import com.paylink.contracts.wallet.CaptureFundsCommand;
import com.paylink.contracts.wallet.HoldFundsCommand;
import com.paylink.contracts.wallet.HoldResult;
import com.paylink.contracts.wallet.ReleaseFundsCommand;
import com.paylink.contracts.ledger.LedgerBucket;
import com.paylink.contracts.ledger.LedgerEntryType;
import com.paylink.contracts.ledger.LedgerPort;
import com.paylink.contracts.ledger.LedgerQueryPort;
import com.paylink.contracts.ledger.LedgerBalance;
import com.paylink.contracts.wallet.WalletBalance;
import com.paylink.contracts.wallet.WalletQueryPort;
import com.paylink.wallet.application.WalletDirectory;
import com.paylink.wallet.domain.Wallet;
import com.paylink.wallet.domain.WalletType;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.jdbc.datasource.DriverManagerDataSource;

class PaymentWalletAdapterTest {

	private final JdbcTemplate jdbc = new JdbcTemplate(new DriverManagerDataSource(
			"jdbc:h2:mem:wallet-adapter;MODE=PostgreSQL;DB_CLOSE_DELAY=-1", "sa", ""));
	private PaymentWalletAdapter wallet;
	private LedgerPort ledger;
	private LedgerQueryPort ledgerQueries;
	private WalletQueryPort walletQueries;
	private WalletDirectory wallets;
	private WalletProvisioningAdapter provisioning;
	private UUID customerId;
	private UUID paymentId;
	private UUID customerWalletId;

	@BeforeEach
	void setUp() {
		jdbc.execute("DROP ALL OBJECTS");
		jdbc.execute("CREATE TABLE user_account (user_id UUID PRIMARY KEY, account_type VARCHAR(20) NOT NULL, "
				+ "account_status VARCHAR(20) NOT NULL)");
		jdbc.execute("CREATE TABLE wallet (wallet_id UUID PRIMARY KEY, owner_user_id UUID UNIQUE, "
				+ "wallet_type VARCHAR(20) NOT NULL, currency CHAR(3) NOT NULL, wallet_code VARCHAR(40), "
				+ "created_at TIMESTAMP WITH TIME ZONE NOT NULL, "
				+ "FOREIGN KEY (owner_user_id) REFERENCES user_account(user_id))");
		jdbc.execute("CREATE TABLE payment_wallet (owner_id VARCHAR(255) PRIMARY KEY)");
		jdbc.execute("""
				CREATE TABLE payment_record (
					payment_id UUID PRIMARY KEY,
					payment_reference VARCHAR(255) UNIQUE NOT NULL,
					owner_id VARCHAR(255) NOT NULL,
					total_amount NUMERIC(12, 2) NOT NULL
				)
				""");
		jdbc.execute("""
				CREATE TABLE payment_wallet_operation (
					operation_id VARCHAR(255) PRIMARY KEY,
					payment_id UUID,
					operation_type VARCHAR(40) NOT NULL,
					request_fingerprint VARCHAR(64) NOT NULL,
					created_at TIMESTAMP WITH TIME ZONE NOT NULL
				)
				""");
		ledger = mock(LedgerPort.class);
		ledgerQueries = mock(LedgerQueryPort.class);
		walletQueries = mock(WalletQueryPort.class);
		wallets = mock(WalletDirectory.class);
		provisioning = mock(WalletProvisioningAdapter.class);
		customerId = UUID.randomUUID();
		paymentId = UUID.randomUUID();
		customerWalletId = UUID.randomUUID();
		addAccount(customerId, "CUSTOMER");
		jdbc.update("INSERT INTO wallet VALUES (?, ?, 'CUSTOMER', 'EGP', NULL, ?)", customerWalletId,
				customerId, Timestamp.from(Instant.now()));
		when(wallets.findByAccountId(customerId)).thenReturn(java.util.Optional.of(new Wallet(
				customerWalletId, customerId, WalletType.CUSTOMER, "EGP", Instant.now(), null)));
		when(ledgerQueries.balanceOf(customerWalletId)).thenReturn(new LedgerBalance(customerWalletId,
				Money.of(new BigDecimal("100.00")), Money.of(BigDecimal.ZERO)));
		when(ledgerQueries.balanceOfPayment(customerWalletId, paymentId, LedgerBucket.HELD))
				.thenReturn(Money.of(new BigDecimal("52.50")));
		when(walletQueries.balanceOf(any())).thenReturn(new WalletBalance(customerWalletId,
				Money.of(new BigDecimal("100.00")), Money.of(BigDecimal.ZERO)));
		wallet = new PaymentWalletAdapter(jdbc, ClockHolder.CLOCK, provisioning, wallets,
				walletQueries, ledgerQueries, ledger);
		jdbc.update("INSERT INTO payment_record VALUES (?, ?, ?, ?)",
				paymentId, "PL-" + paymentId, customerId.toString(), new BigDecimal("52.50"));
	}

	@Test
	void openWalletIsIdempotentAndCreatesAnEmptyWallet() {
		UUID accountId = UUID.randomUUID();
		addAccount(accountId, "CUSTOMER");
		WalletProvisioningAdapter provisioning = new WalletProvisioningAdapter(jdbc,
				ClockHolder.CLOCK, accountPort());

		provisioning.openWallet(accountId);
		provisioning.openWallet(accountId);

		assertEquals(1, jdbc.queryForObject("SELECT COUNT(*) FROM payment_wallet WHERE owner_id = ?",
				Integer.class, accountId.toString()));
	}

	@Test
	void holdIsIdempotentAndCaptureRecordsBillFeeAndAgentCommission() {
		HoldFundsCommand hold = new HoldFundsCommand(
				customerId, paymentId, Money.of(new BigDecimal("52.50")), "PL-1:hold");
		HoldResult first = wallet.hold(hold);
		HoldResult replay = wallet.hold(hold);
		assertTrue(first.held());
		assertEquals(first.holdId(), replay.holdId());

		UUID agentId = UUID.randomUUID();
		addAccount(agentId, "AGENT");
		UUID agentWalletId = UUID.randomUUID();
		UUID clearingWalletId = UUID.randomUUID();
		UUID revenueWalletId = UUID.randomUUID();
		insertWallet(agentId, agentWalletId, "AGENT");
		when(wallets.findByAccountId(agentId)).thenReturn(java.util.Optional.of(new Wallet(agentWalletId,
				agentId, WalletType.AGENT, "EGP", Instant.now(), null)));
		when(provisioning.openSystemWallet("BILLER_CLEARING")).thenReturn(systemWallet(clearingWalletId, "BILLER_CLEARING"));
		when(provisioning.openSystemWallet("PAYLINK_REVENUE")).thenReturn(systemWallet(revenueWalletId, "PAYLINK_REVENUE"));
		wallet.capture(new CaptureFundsCommand(
				paymentId, "PL-1:capture", Money.of(new BigDecimal("50.00")),
				Money.of(new BigDecimal("2.50")), agentId, Money.of(new BigDecimal("1.00"))));
		wallet.capture(new CaptureFundsCommand(
				paymentId, "PL-1:capture", Money.of(new BigDecimal("50.00")),
				Money.of(new BigDecimal("2.50")), agentId, Money.of(new BigDecimal("1.00"))));

		org.mockito.ArgumentCaptor<com.paylink.contracts.ledger.LedgerPostingCommand> postings =
				org.mockito.ArgumentCaptor.forClass(com.paylink.contracts.ledger.LedgerPostingCommand.class);
		verify(ledger, org.mockito.Mockito.times(2)).post(postings.capture());
		assertEquals(4, postings.getAllValues().getFirst().entries().size());
		assertTrue(postings.getAllValues().getFirst().entries().stream()
				.anyMatch(entry -> entry.type() == LedgerEntryType.BILLER_SETTLEMENT));
		assertEquals(first.holdId(), postings.getAllValues().getFirst().entries().getFirst().holdId());
	}

	@Test
	void releaseReturnsTheHeldAmountThroughALedgerPosting() {
		wallet.release(new ReleaseFundsCommand(paymentId, "PL-1:release", "Payment cancelled"));
		wallet.release(new ReleaseFundsCommand(paymentId, "PL-1:release", "Payment cancelled"));

		org.mockito.ArgumentCaptor<com.paylink.contracts.ledger.LedgerPostingCommand> posting =
				org.mockito.ArgumentCaptor.forClass(com.paylink.contracts.ledger.LedgerPostingCommand.class);
		verify(ledger).post(posting.capture());
		assertEquals(2, posting.getValue().entries().size());
		assertEquals(LedgerEntryType.RELEASE, posting.getValue().entries().getFirst().type());
		assertEquals(posting.getValue().entries().getFirst().holdId(),
				posting.getValue().entries().getLast().holdId());
	}

	@Test
	void agentCashTransferMovesFundsThroughWalletAndIsIdempotent() {
		UUID agentId = UUID.randomUUID();
		addAccount(agentId, "AGENT");
		UUID agentWalletId = UUID.randomUUID();
		UUID customerWalletId2 = UUID.randomUUID();
		insertWallet(agentId, agentWalletId, "AGENT");
		insertWallet(customerId, customerWalletId2, "CUSTOMER");
		when(wallets.findByAccountId(agentId)).thenReturn(java.util.Optional.of(new Wallet(agentWalletId,
				agentId, WalletType.AGENT, "EGP", Instant.now(), null)));
		when(wallets.findByAccountId(customerId)).thenReturn(java.util.Optional.of(new Wallet(customerWalletId2,
				customerId, WalletType.CUSTOMER, "EGP", Instant.now(), null)));
		when(ledgerQueries.balanceOf(agentWalletId)).thenReturn(new LedgerBalance(agentWalletId,
				Money.of(new BigDecimal("75.00")), Money.of(BigDecimal.ZERO)));

		wallet.transferAgentCash(agentId, customerId, Money.of(new BigDecimal("25.00")), "CASH-1");
		wallet.transferAgentCash(agentId, customerId, Money.of(new BigDecimal("25.00")), "CASH-1");

		verify(ledger).post(any());
	}

	private void addAccount(UUID accountId, String type) {
		jdbc.update("INSERT INTO user_account VALUES (?, ?, 'ACTIVE')", accountId, type);
	}

	private void insertWallet(UUID ownerId, UUID walletId, String type) {
		jdbc.update("INSERT INTO wallet VALUES (?, ?, ?, 'EGP', NULL, ?)", walletId, ownerId, type,
				Timestamp.from(Instant.now()));
	}

	private Wallet systemWallet(UUID walletId, String code) {
		jdbc.update("INSERT INTO wallet VALUES (?, NULL, 'SYSTEM', 'EGP', ?, ?)", walletId, code,
				Timestamp.from(Instant.now()));
		return new Wallet(walletId, null, WalletType.SYSTEM, "EGP", Instant.now(), code);
	}

	private AccountPort accountPort() {
		return new AccountPort() {
			@Override
			public AccountSnapshot findRequired(UUID accountId) {
				return jdbc.queryForObject("SELECT account_type, account_status FROM user_account "
						+ "WHERE user_id = ?", (result, row) -> new AccountSnapshot(accountId,
								AccountType.valueOf(result.getString(1)), AccountStatus.valueOf(result.getString(2)),
								VerificationLevel.BASIC, null), accountId);
			}

			@Override
			public void blockUntil(UUID accountId, Instant blockedUntil,
					String reason, String operationId) {
				throw new UnsupportedOperationException("not used by wallet tests");
			}
		};
	}

	private static final class ClockHolder {
		private static final java.time.Clock CLOCK = java.time.Clock.systemUTC();
	}
}
