package com.paylink.payment.application;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.junit.jupiter.api.Assertions.assertThrows;

import java.math.BigDecimal;
import java.time.Instant;
import java.util.UUID;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;

import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.context.annotation.Import;
import org.springframework.dao.DataIntegrityViolationException;

import com.paylink.PaylinkTestPorts;
import com.paylink.contracts.common.Money;
import com.paylink.contracts.payment.QuoteConsumptionCommand;
import com.paylink.contracts.payment.QuoteConsumptionException;
import com.paylink.contracts.payment.QuotePort;
import com.paylink.contracts.payment.QuoteSnapshot;

@SpringBootTest
@Import(PaylinkTestPorts.class)
class QuotePersistenceIntegrationTests {
	private static final Instant CREATED_AT = Instant.parse("2026-12-12T12:00:00Z");
	private static final Instant EXPIRES_AT = CREATED_AT.plusSeconds(300);

	@Autowired
	private QuotePort quotePort;

	@Autowired
	private PaymentSupportDetailsRepository supportDetails;

	@Test
	void supportDetailsUseTheConsumedServerQuote() {
		var quote = quote();
		quotePort.save(quote);
		var command = consumption(quote, ACCOUNT_ID, BILLER_CODE, SERVICE_CODE, AGENT_ID,
				FINGERPRINT, CREATED_AT.plusSeconds(1));
		assertTrue(supportDetails.findByPaymentId(command.paymentId()).isEmpty());
		quotePort.consume(command);
		var details = supportDetails.findByPaymentId(command.paymentId()).orElseThrow();
		assertEquals(quote.billerCode(), details.billerCode());
		assertEquals(quote.serviceCode(), details.serviceCode());
		assertEquals(quote.billAmount(), details.billAmount());
		assertEquals(quote.feeAmount(), details.feeAmount());
		assertEquals(quote.totalAmount(), details.totalAmount());
		assertTrue(supportDetails.findByPaymentId(UUID.randomUUID()).isEmpty());
	}

	@Test
	void savingTheSameSnapshotCannotReopenAConsumedQuote() {
		var quote = quote();
		quotePort.save(quote);
		quotePort.consume(consumption(quote, ACCOUNT_ID, BILLER_CODE, SERVICE_CODE, AGENT_ID,
				FINGERPRINT, CREATED_AT.plusSeconds(1)));

		assertThrows(DataIntegrityViolationException.class, () -> quotePort.save(quote));
		var replay = assertThrows(QuoteConsumptionException.class, () -> quotePort.consume(
				consumption(quote, ACCOUNT_ID, BILLER_CODE, SERVICE_CODE, AGENT_ID,
						FINGERPRINT, CREATED_AT.plusSeconds(2))));
		assertEquals(QuoteConsumptionException.Reason.ALREADY_CONSUMED, replay.reason());
	}

	@Test
	void consumesTheExactPersistedSnapshotOnce() {
		QuoteSnapshot quote = quote();
		quotePort.save(quote);
		QuoteConsumptionCommand command = consumption(quote, ACCOUNT_ID, BILLER_CODE,
				SERVICE_CODE, quote.agentAccountId(), FINGERPRINT, EXPIRES_AT.minusSeconds(1));

		QuoteSnapshot consumed = quotePort.consume(command);

		assertEquals(quote, consumed);
		QuoteConsumptionException replay = assertThrows(QuoteConsumptionException.class,
				() -> quotePort.consume(command));
		assertEquals(QuoteConsumptionException.Reason.ALREADY_CONSUMED, replay.reason());
	}

	@Test
	void rejectsQuoteForAnotherAccountWithoutRevealingItsExistence() {
		QuoteSnapshot quote = quote();
		quotePort.save(quote);

		QuoteConsumptionException failure = assertThrows(QuoteConsumptionException.class,
				() -> quotePort.consume(consumption(quote, UUID.randomUUID(), BILLER_CODE,
						SERVICE_CODE, quote.agentAccountId(), FINGERPRINT,
						EXPIRES_AT.minusSeconds(1))));

		assertEquals(QuoteConsumptionException.Reason.NOT_FOUND, failure.reason());
	}

	@Test
	void rejectsChangedBillerServiceAgentOrCustomerInputs() {
		for (int mismatch = 0; mismatch < 4; mismatch++) {
			QuoteSnapshot quote = quote();
			quotePort.save(quote);
			String biller = mismatch == 0 ? "OTHER_BILLER" : BILLER_CODE;
			String service = mismatch == 1 ? "OTHER_SERVICE" : SERVICE_CODE;
			String fingerprint = mismatch == 2 ? "changed-fingerprint" : FINGERPRINT;
			UUID agentAccountId = mismatch == 3 ? UUID.randomUUID() : quote.agentAccountId();

			QuoteConsumptionException failure = assertThrows(QuoteConsumptionException.class,
					() -> quotePort.consume(consumption(quote, ACCOUNT_ID, biller, service,
							agentAccountId, fingerprint, EXPIRES_AT.minusSeconds(1))));

			assertEquals(QuoteConsumptionException.Reason.DETAILS_MISMATCH, failure.reason());
		}
	}

	@Test
	void rejectsQuoteAtTheExpiryBoundary() {
		QuoteSnapshot quote = quote();
		quotePort.save(quote);

		QuoteConsumptionException failure = assertThrows(QuoteConsumptionException.class,
				() -> quotePort.consume(consumption(quote, ACCOUNT_ID, BILLER_CODE,
						SERVICE_CODE, quote.agentAccountId(), FINGERPRINT, EXPIRES_AT)));

		assertEquals(QuoteConsumptionException.Reason.EXPIRED, failure.reason());
	}

	@Test
	void concurrentConsumptionAllowsExactlyOnePayment() throws Exception {
		QuoteSnapshot quote = quote();
		quotePort.save(quote);
		QuoteConsumptionCommand first = consumption(quote, ACCOUNT_ID, BILLER_CODE,
				SERVICE_CODE, quote.agentAccountId(), FINGERPRINT, EXPIRES_AT.minusSeconds(1));
		QuoteConsumptionCommand second = new QuoteConsumptionCommand(quote.quoteId(), ACCOUNT_ID,
				quote.agentAccountId(), UUID.randomUUID(), BILLER_CODE, SERVICE_CODE, FINGERPRINT,
				EXPIRES_AT.minusSeconds(1));
		CountDownLatch ready = new CountDownLatch(2);
		CountDownLatch start = new CountDownLatch(1);

		try (ExecutorService executor = Executors.newFixedThreadPool(2)) {
			Future<Boolean> firstResult = executor.submit(() -> tryConsume(first, ready, start));
			Future<Boolean> secondResult = executor.submit(() -> tryConsume(second, ready, start));
			ready.await();
			start.countDown();

			boolean oneSucceeded = firstResult.get();
			boolean twoSucceeded = secondResult.get();
			assertTrue(oneSucceeded ^ twoSucceeded);
		}
	}

	private boolean tryConsume(QuoteConsumptionCommand command, CountDownLatch ready,
			CountDownLatch start) throws InterruptedException {
		ready.countDown();
		start.await();
		try {
			quotePort.consume(command);
			return true;
		} catch (QuoteConsumptionException exception) {
			assertEquals(QuoteConsumptionException.Reason.ALREADY_CONSUMED, exception.reason());
			return false;
		}
	}

	private QuoteConsumptionCommand consumption(QuoteSnapshot quote, UUID accountId, String biller,
			String service, UUID agentAccountId, String fingerprint, Instant consumedAt) {
		return new QuoteConsumptionCommand(quote.quoteId(), accountId, agentAccountId,
				UUID.randomUUID(), biller, service, fingerprint, consumedAt);
	}

	private QuoteSnapshot quote() {
		return new QuoteSnapshot(UUID.randomUUID(), ACCOUNT_ID, AGENT_ID, UUID.randomUUID(), BILLER_CODE,
				SERVICE_CODE, FINGERPRINT, money("350.00"), money("2.50"), money("352.50"),
				"fee-rule-123", CREATED_AT, EXPIRES_AT, "provider-reference-123");
	}

	private Money money(String amount) {
		return Money.of(new BigDecimal(amount));
	}

	private static final UUID ACCOUNT_ID = UUID.randomUUID();
	private static final UUID AGENT_ID = UUID.randomUUID();
	private static final String BILLER_CODE = "ELECTROCO";
	private static final String SERVICE_CODE = "ELECTRICITY";
	private static final String FINGERPRINT = "0123456789abcdef0123456789abcdef0123456789abcdef0123456789abcdef";
}
