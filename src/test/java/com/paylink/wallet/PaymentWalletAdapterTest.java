package com.paylink.wallet;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.math.BigDecimal;
import java.sql.Timestamp;
import java.time.Instant;
import java.util.UUID;

import com.paylink.contracts.common.Money;
import com.paylink.contracts.wallet.CaptureFundsCommand;
import com.paylink.contracts.wallet.HoldFundsCommand;
import com.paylink.contracts.wallet.HoldResult;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.jdbc.datasource.DriverManagerDataSource;

class PaymentWalletAdapterTest {

	private final JdbcTemplate jdbc = new JdbcTemplate(new DriverManagerDataSource(
			"jdbc:h2:mem:wallet-adapter;MODE=PostgreSQL;DB_CLOSE_DELAY=-1", "sa", ""));
	private PaymentWalletAdapter wallet;
	private UUID customerId;
	private UUID paymentId;

	@BeforeEach
	void setUp() {
		jdbc.execute("DROP ALL OBJECTS");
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
				CREATE TABLE payment_ledger_entry (
					entry_id UUID PRIMARY KEY,
					owner_id VARCHAR(255) NOT NULL,
					payment_reference VARCHAR(255),
					bucket VARCHAR(20) NOT NULL,
					amount NUMERIC(12, 2) NOT NULL,
					created_at TIMESTAMP WITH TIME ZONE NOT NULL,
					operation_id VARCHAR(255)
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
		jdbc.execute("""
				CREATE TABLE payment_financial_entry (
					entry_id UUID PRIMARY KEY,
					payment_id UUID NOT NULL,
					operation_id VARCHAR(255) NOT NULL,
					entry_type VARCHAR(40) NOT NULL,
					account_id UUID,
					amount NUMERIC(12, 2) NOT NULL,
					created_at TIMESTAMP WITH TIME ZONE NOT NULL,
					UNIQUE (operation_id, entry_type)
				)
				""");
		wallet = new PaymentWalletAdapter(jdbc, ClockHolder.CLOCK, org.mockito.Mockito.mock(com.paylink.contracts.audit.AuditPort.class));
		customerId = UUID.randomUUID();
		paymentId = UUID.randomUUID();
		jdbc.update("INSERT INTO payment_wallet VALUES (?)", customerId.toString());
		jdbc.update("INSERT INTO payment_record VALUES (?, ?, ?, ?)",
				paymentId, "PL-" + paymentId, customerId.toString(), new BigDecimal("52.50"));
		jdbc.update("INSERT INTO payment_ledger_entry VALUES (?, ?, NULL, 'AVAILABLE', ?, ?, NULL)",
				UUID.randomUUID(), customerId.toString(), new BigDecimal("100.00"), Timestamp.from(Instant.now()));
	}

	@Test
	void holdIsIdempotentAndCaptureRecordsBillFeeAndAgentCommission() {
		HoldFundsCommand hold = new HoldFundsCommand(
				customerId, paymentId, Money.of(new BigDecimal("52.50")), "PL-1:hold");
		HoldResult first = wallet.hold(hold);
		HoldResult replay = wallet.hold(hold);
		assertTrue(first.held());
		assertEquals(first.holdId(), replay.holdId());
		assertEquals(new BigDecimal("47.50"), wallet.balanceOf(customerId).available().amount());
		assertEquals(new BigDecimal("52.50"), wallet.balanceOf(customerId).held().amount());

		UUID agentId = UUID.randomUUID();
		wallet.capture(new CaptureFundsCommand(
				paymentId, "PL-1:capture", Money.of(new BigDecimal("50.00")),
				Money.of(new BigDecimal("2.50")), agentId, Money.of(new BigDecimal("1.00"))));
		wallet.capture(new CaptureFundsCommand(
				paymentId, "PL-1:capture", Money.of(new BigDecimal("50.00")),
				Money.of(new BigDecimal("2.50")), agentId, Money.of(new BigDecimal("1.00"))));

		assertEquals(new BigDecimal("0.00"), wallet.balanceOf(customerId).held().amount());
		assertEquals(3, jdbc.queryForObject("SELECT COUNT(*) FROM payment_financial_entry", Integer.class));
		assertEquals(new BigDecimal("1.50"), jdbc.queryForObject(
				"SELECT amount FROM payment_financial_entry WHERE entry_type = 'PAYLINK_FEE_INCOME'", BigDecimal.class));
		assertEquals(new BigDecimal("1.00"), jdbc.queryForObject(
				"SELECT amount FROM payment_financial_entry WHERE entry_type = 'AGENT_COMMISSION'", BigDecimal.class));
		assertEquals(new BigDecimal("1.00"), wallet.balanceOf(agentId).available().amount());
	}

	@Test
	void agentCashTransferMovesFundsThroughWalletAndIsIdempotent() {
		UUID agentId = UUID.randomUUID();
		jdbc.update("INSERT INTO payment_wallet VALUES (?)", agentId.toString());
		jdbc.update("INSERT INTO payment_ledger_entry VALUES (?, ?, NULL, 'AVAILABLE', ?, ?, NULL)",
				UUID.randomUUID(), agentId.toString(), new BigDecimal("75.00"), Timestamp.from(Instant.now()));

		wallet.transferAgentCash(agentId, customerId, Money.of(new BigDecimal("25.00")), "CASH-1");
		wallet.transferAgentCash(agentId, customerId, Money.of(new BigDecimal("25.00")), "CASH-1");

		assertEquals(new BigDecimal("50.00"), wallet.balanceOf(agentId).available().amount());
		assertEquals(new BigDecimal("125.00"), wallet.balanceOf(customerId).available().amount());
	}

	private static final class ClockHolder {
		private static final java.time.Clock CLOCK = java.time.Clock.systemUTC();
	}
}
