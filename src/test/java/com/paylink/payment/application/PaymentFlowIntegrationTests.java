package com.paylink.payment.application;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import java.math.BigDecimal;
import java.time.Instant;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.concurrent.Executors;
import java.util.concurrent.TimeUnit;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.context.annotation.Import;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.context.bean.override.mockito.MockitoSpyBean;

import com.paylink.PaylinkTestPorts;
import com.paylink.contracts.biller.BillerGatewayPort;
import com.paylink.contracts.biller.ProviderOutcome;
import com.paylink.contracts.biller.ProviderOutcomeType;
import com.paylink.contracts.catalog.BillerCatalogPort;
import com.paylink.contracts.catalog.BillerServiceDefinition;
import com.paylink.contracts.common.Money;
import com.paylink.contracts.fee.FeeCalculator;
import com.paylink.contracts.fee.PaymentLimitRule;
import com.paylink.contracts.fee.PaymentLimitRulePort;
import com.paylink.contracts.payment.PaymentStatus;
import com.paylink.contracts.payment.QuotePort;
import com.paylink.contracts.payment.QuoteSnapshot;
import com.paylink.contracts.wallet.CaptureFundsCommand;
import com.paylink.contracts.wallet.HoldFundsCommand;
import com.paylink.contracts.wallet.HoldResult;
import com.paylink.contracts.wallet.WalletPort;

@SpringBootTest(properties = "spring.datasource.url=${execution.test.url:jdbc:h2:mem:payment-flow;DB_CLOSE_DELAY=-1}")
@Import(PaylinkTestPorts.class)
class PaymentFlowIntegrationTests {
	@Autowired PaymentInitiationService initiation;
	@Autowired PaymentExecutionService execution;
	@Autowired PaymentQueryService queries;
	@Autowired QuotePort quotes;
	@Autowired JdbcTemplate db;
	@MockitoBean(extraInterfaces = {com.paylink.contracts.wallet.AgentCashTransferPort.class,
			com.paylink.contracts.wallet.WalletTopUpPort.class}) WalletPort wallet;
	@MockitoBean PaymentLimitRulePort rules;
	@MockitoBean BillerCatalogPort catalog;
	@MockitoBean BillerGatewayPort gateway;
	@MockitoSpyBean FeeCalculator fees;

	private final UUID customer = UUID.randomUUID();
	private final UUID agent = UUID.randomUUID();
	private final UUID service = UUID.randomUUID();
	private final PaymentInitiationCommand command = new PaymentInitiationCommand(customer, agent,
			UUID.randomUUID(), "ElectroCo", "electric", Map.of("meter", "123"), "first");
	private final Money total = Money.of(BigDecimal.valueOf(11));

	@BeforeEach
	void setup() {
		var now = Instant.now();
		quotes.save(new QuoteSnapshot(command.quoteId(), customer, agent, service, command.billerCode(),
				command.serviceCode(), command.customerInputFingerprint(), Money.of(BigDecimal.TEN),
				Money.of(BigDecimal.ONE), total, "rule", now, now.plusSeconds(300), "provider-reference"));
		when(rules.findRequired(any(), any())).thenReturn(new PaymentLimitRule(total, Money.of(BigDecimal.ONE), total));
		when(catalog.findActiveService(command.billerCode(), command.serviceCode())).thenReturn(definition(true));
		when(wallet.hold(any())).thenReturn(new HoldResult(UUID.randomUUID(), true, null));
	}

	@Test
	void concurrentAgentRequestsCreateOneHoldOneAttemptAndOneSubmission() throws Exception {
		try (var pool = Executors.newFixedThreadPool(2)) {
			var first = pool.submit(() -> initiation.initiate(command));
			var replay = pool.submit(() -> initiation.initiate(command));
			var result = first.get(10, TimeUnit.SECONDS);
			assertEquals(result, replay.get(10, TimeUnit.SECONDS));
			var payment = result.paymentId();
			verify(wallet).hold(new HoldFundsCommand(agent, payment, total, payment + ":hold"));
			assertEquals(List.of(agent), db.queryForList("select account_id from payment_attempt where payment_id=?",
					UUID.class, payment));
			assertEquals(agent, db.queryForObject("select account_id from daily_payment_limit_reservation where operation_id=?",
					UUID.class, payment.toString()));
			assertEquals(List.of(customer), db.queryForList("select account_id from payment_execution where payment_id=?",
					UUID.class, payment));
		}
	}

	@Test
	void completionUsesTheSnapshottedFeeAndPaysAgentCommissionOnce() {
		var result = initiation.initiate(command);
		when(catalog.findActiveService(command.billerCode(), command.serviceCode())).thenReturn(definition(false));
		when(gateway.submit(any())).thenReturn(new ProviderOutcome(ProviderOutcomeType.COMPLETED, "confirmed", null));
		execution.process(result.paymentReference());
		execution.process(result.paymentReference());
		assertEquals(result, initiation.initiate(command));
		assertEquals(PaymentStatus.COMPLETED, queries.findById(result.paymentId()).orElseThrow().status());
		verify(gateway).submit(any());
		verify(fees, never()).quote(any(), any());
		verify(fees).agentCommission(Money.of(BigDecimal.ONE));
		verify(wallet).capture(new CaptureFundsCommand(result.paymentId(), result.paymentId() + ":capture",
				Money.of(BigDecimal.TEN), Money.of(BigDecimal.ONE), agent, Money.of(new BigDecimal("0.40"))));
		assertEquals("COMMITTED", db.queryForObject("select status from daily_payment_limit_reservation where operation_id=?",
				String.class, result.paymentId().toString()));
	}

	@Test
	void conflictPersistsARejectedAttemptAndLeavesTheOriginalReplayable() {
		var original = initiation.initiate(command);
		var conflict = new PaymentInitiationCommand(customer, agent, command.quoteId(), command.billerCode(),
				command.serviceCode(), Map.of("meter", "456"), command.idempotencyKey());
		assertThrows(IdempotencyConflictException.class, () -> initiation.initiate(conflict));
		assertEquals(original, initiation.initiate(command));
		assertEquals(List.of("IDEMPOTENCY_KEY_CONFLICT"), db.queryForList(
				"select rejection_reason from payment_attempt where account_id=? and payment_id<>?",
				String.class, agent, original.paymentId()));
		verify(wallet).hold(any());
	}

	@Test
	void rejectedPaymentIsSearchableWithItsReasonAndNoJob() {
		when(wallet.hold(any())).thenReturn(HoldResult.rejected("INSUFFICIENT_FUNDS"));
		var result = initiation.initiate(command);
		assertEquals(PaymentStatus.REJECTED, result.status());
		var view = queries.findById(result.paymentId()).orElseThrow();
		assertEquals(view, queries.findByReference(result.paymentReference()).orElseThrow());
		assertEquals(PaymentStatus.REJECTED, view.status());
		assertEquals(1, view.history().size());
		assertEquals("INSUFFICIENT_FUNDS", view.history().getFirst().reason());
		assertEquals(0, db.queryForObject("select count(*) from payment_execution where payment_id=?",
				Integer.class, result.paymentId()));
		assertEquals("RELEASED", db.queryForObject("select status from daily_payment_limit_reservation where operation_id=?",
				String.class, result.paymentId().toString()));
	}

	@Test
	void serviceDisabledAfterInquiryPreventsANewHold() {
		when(catalog.findActiveService(command.billerCode(), command.serviceCode())).thenReturn(definition(false));
		var result = initiation.initiate(command);
		assertEquals(PaymentStatus.REJECTED, result.status());
		assertEquals("SERVICE_UNAVAILABLE", result.rejectionReason());
		verify(wallet, never()).hold(any());
	}

	private BillerServiceDefinition definition(boolean active) {
		return new BillerServiceDefinition(service, command.billerCode(), command.serviceCode(),
				active, null, null, List.of());
	}
}
