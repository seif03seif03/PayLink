package com.paylink.payment.application;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.argThat;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import java.math.BigDecimal;
import java.time.Clock;
import java.time.Instant;
import java.time.ZoneOffset;
import java.util.List;
import java.util.UUID;

import org.junit.jupiter.api.Test;

import com.paylink.contracts.catalog.BillerCatalogPort;
import com.paylink.contracts.catalog.BillerServiceDefinition;
import com.paylink.contracts.common.Money;
import com.paylink.contracts.fraud.FraudCheckPort;
import com.paylink.contracts.fraud.FraudDecision;
import com.paylink.contracts.payment.PaymentStatus;
import com.paylink.contracts.payment.QuotePort;
import com.paylink.contracts.payment.QuoteSnapshot;

class PaymentInitiationServiceTests {
	private static final UUID ACCOUNT_ID = UUID.randomUUID();
	private static final UUID AGENT_ID = UUID.randomUUID();
	private static final UUID QUOTE_ID = UUID.randomUUID();
	private static final Instant NOW = Instant.parse("2026-12-16T10:00:00Z");

	@Test
	void differentBillerAndServiceCodesCannotShareAFingerprint() {
		var first = new PaymentInitiationCommand(ACCOUNT_ID, AGENT_ID, QUOTE_ID, "A|B", "C",
				java.util.Map.of(), "key");
		var second = new PaymentInitiationCommand(ACCOUNT_ID, AGENT_ID, QUOTE_ID, "A", "B|C",
				java.util.Map.of(), "key");
		assertNotEquals(PaymentInitiationService.fingerprint(first), PaymentInitiationService.fingerprint(second));
	}

	@Test
	void rejectsUnstorableKeysBeforeInitiation() {
		assertEquals(255, command("k".repeat(255)).idempotencyKey().length());
		assertThrows(IllegalArgumentException.class, () -> command("k".repeat(256)));
	}

	@Test
	void exactReplayReturnsTheOriginalPaymentWithoutAnotherFraudAttempt() {
		Fixture fixture = new Fixture();
		PaymentInitiationResult original = new PaymentInitiationResult(UUID.randomUUID(),
				"PAY-001", PaymentStatus.FUNDS_HELD, null);
		PaymentInitiationCommand command = command("key-1");
		when(fixture.idempotency.resolve(eq(ACCOUNT_ID), eq("key-1"),
				any(), any())).thenReturn(PaymentIdempotencyResolution.result(original));

		PaymentInitiationResult replay = fixture.service.initiate(command);

		assertEquals(original, replay);
		verify(fixture.fraud, never()).checkNewAttempt(any());
		verify(fixture.quotes, never()).consume(any());
	}

	@Test
	void conflictingKeyReuseIsRejectedAndRecordedAsAFraudAttempt() {
		Fixture fixture = new Fixture();
		when(fixture.idempotency.resolve(eq(ACCOUNT_ID), eq("key-1"),
				any(), any())).thenReturn(PaymentIdempotencyResolution.keyConflict());
		when(fixture.fraud.checkNewAttempt(any())).thenReturn(FraudDecision.deny(
				"IDEMPOTENCY_KEY_CONFLICT"));

		IdempotencyConflictException exception = assertThrows(IdempotencyConflictException.class,
				() -> fixture.service.initiate(command("key-1")));

		assertEquals("IDEMPOTENCY_KEY_CONFLICT", exception.getMessage());
		verify(fixture.fraud).checkNewAttempt(argThat(request -> AGENT_ID.equals(request.accountId())));
		verify(fixture.quotes, never()).consume(any());
	}

	@Test
	void firstRequestConsumesQuoteRunsFraudAndReservesTheQuotedBillAmount() {
		Fixture fixture = new Fixture();
		when(fixture.idempotency.resolve(eq(ACCOUNT_ID), eq("key-1"), any(), any()))
				.thenAnswer(invocation -> PaymentIdempotencyResolution.result(
						invocation.<java.util.function.Supplier<PaymentInitiationResult>>
								getArgument(3).get()));
		when(fixture.quotes.consume(any())).thenReturn(fixture.quote);
		when(fixture.catalog.findActiveService("ELECTROCO", "ELECTRICITY"))
				.thenReturn(new BillerServiceDefinition(fixture.quote.serviceId(), "ELECTROCO",
						"ELECTRICITY", true, null, null, List.of()));
		when(fixture.fraud.checkNewAttempt(any())).thenReturn(FraudDecision.allow());
		when(fixture.limits.checkAndReserve(any())).thenReturn(PaymentLimitDecision.allow());
		when(fixture.funding.hold(any())).thenReturn(PaymentFundingDecision.approved());

		PaymentInitiationResult result = fixture.service.initiate(command("key-1"));

		assertEquals(PaymentStatus.FUNDS_HELD, result.status());
		verify(fixture.fraud).checkNewAttempt(argThat(request -> AGENT_ID.equals(request.accountId())));
		verify(fixture.limits).checkAndReserve(argThat(request -> AGENT_ID.equals(request.accountId())
				&& money("100.00").equals(request.billAmount())));
		verify(fixture.funding).hold(any());
		verify(fixture.queue).enqueue(result, fixture.quote, command("key-1").customerInputs());
		verify(fixture.idempotency).resolve(eq(ACCOUNT_ID), eq("key-1"), any(), any());
	}

	@Test
	void quoteWithoutProviderReferenceCannotReserveOrHoldFunds() {
		Fixture fixture = new Fixture();
		var q = fixture.quote;
		var oldQuote = new QuoteSnapshot(q.quoteId(), q.accountId(), q.agentAccountId(), q.serviceId(),
				q.billerCode(), q.serviceCode(), q.customerInputFingerprint(), q.billAmount(), q.feeAmount(),
				q.totalAmount(), q.feeRuleReference(), q.createdAt(), q.expiresAt());
		when(fixture.idempotency.resolve(eq(ACCOUNT_ID), eq("key-1"), any(), any()))
				.thenAnswer(invocation -> PaymentIdempotencyResolution.result(
						invocation.<java.util.function.Supplier<PaymentInitiationResult>>getArgument(3).get()));
		when(fixture.quotes.consume(any())).thenReturn(oldQuote);
		when(fixture.fraud.checkNewAttempt(any())).thenReturn(FraudDecision.allow());
		var result = fixture.service.initiate(command("key-1"));
		assertEquals(PaymentStatus.REJECTED, result.status());
		assertEquals("QUOTE_REQUIRES_NEW_INQUIRY", result.rejectionReason());
		verify(fixture.limits, never()).checkAndReserve(any());
		verify(fixture.funding, never()).hold(any());
	}

	private PaymentInitiationCommand command(String key) {
		return new PaymentInitiationCommand(ACCOUNT_ID, AGENT_ID, QUOTE_ID, "ELECTROCO",
				"ELECTRICITY", java.util.Map.of("meter", "123"), key);
	}

	private static Money money(String amount) {
		return Money.of(new BigDecimal(amount));
	}

	private static final class Fixture {
		private final QuotePort quotes = mock(QuotePort.class);
		private final BillerCatalogPort catalog = mock(BillerCatalogPort.class);
		private final FraudCheckPort fraud = mock(FraudCheckPort.class);
		private final PaymentLimitService limits = mock(PaymentLimitService.class);
		private final PaymentFundingService funding = mock(PaymentFundingService.class);
		private final PaymentIdempotencyPort idempotency = mock(PaymentIdempotencyPort.class);
		private final QuoteSnapshot quote = new QuoteSnapshot(QUOTE_ID, ACCOUNT_ID, AGENT_ID,
				UUID.randomUUID(), "ELECTROCO", "ELECTRICITY", "fingerprint", money("100.00"),
				money("2.00"), money("102.00"), "fee-rule", NOW.minusSeconds(30),
				NOW.plusSeconds(300), "provider-reference");
		private final PaymentSubmissionQueue queue = mock(PaymentSubmissionQueue.class);
		private final PaymentInitiationService service = new PaymentInitiationService(quotes, fraud,
				limits, funding, idempotency, queue, Clock.fixed(NOW, ZoneOffset.UTC), catalog);
	}
}
