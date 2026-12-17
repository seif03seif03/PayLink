package com.paylink.payment.application;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.UUID;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;
import java.util.concurrent.atomic.AtomicInteger;

import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.context.annotation.Import;

import com.paylink.PaylinkTestPorts;
import com.paylink.contracts.payment.PaymentStatus;

@SpringBootTest
@Import(PaylinkTestPorts.class)
class PaymentIdempotencyPersistenceIntegrationTests {
	@Autowired
	private PaymentIdempotencyPort idempotencyPort;

	@Test
	void concurrentExactRequestsRunTheFirstRequestExactlyOnce() throws Exception {
		UUID accountId = UUID.randomUUID();
		String key = "key-" + UUID.randomUUID();
		String fingerprint = "a".repeat(64);
		PaymentInitiationResult original = new PaymentInitiationResult(UUID.randomUUID(),
				"PAY-" + UUID.randomUUID(), PaymentStatus.FUNDS_HELD, null);
		AtomicInteger executions = new AtomicInteger();
		CountDownLatch ready = new CountDownLatch(2);
		CountDownLatch start = new CountDownLatch(1);

		try (ExecutorService executor = Executors.newFixedThreadPool(2)) {
			Future<PaymentIdempotencyResolution> first = executor.submit(
					() -> resolve(accountId, key, fingerprint, original, executions, ready, start));
			Future<PaymentIdempotencyResolution> second = executor.submit(
					() -> resolve(accountId, key, fingerprint, original, executions, ready, start));
			ready.await();
			start.countDown();

			PaymentIdempotencyResolution firstResult = first.get();
			PaymentIdempotencyResolution secondResult = second.get();
			assertEquals(1, executions.get());
			assertFalse(firstResult.conflict());
			assertFalse(secondResult.conflict());
			assertEquals(original, firstResult.result());
			assertEquals(original, secondResult.result());
		}
	}

	@Test
	void conflictingReuseDoesNotRunTheFirstRequestAgain() {
		UUID accountId = UUID.randomUUID();
		String key = "key-" + UUID.randomUUID();
		AtomicInteger executions = new AtomicInteger();
		PaymentInitiationResult original = new PaymentInitiationResult(UUID.randomUUID(),
				"PAY-" + UUID.randomUUID(), PaymentStatus.FUNDS_HELD, null);

		PaymentIdempotencyResolution first = idempotencyPort.resolve(accountId, key,
				"a".repeat(64), () -> firstResult(original, executions));
		PaymentIdempotencyResolution conflict = idempotencyPort.resolve(accountId, key,
				"b".repeat(64), () -> firstResult(original, executions));

		assertTrue(first.result().equals(original));
		assertTrue(conflict.conflict());
		assertEquals(1, executions.get());
	}

	private PaymentIdempotencyResolution resolve(UUID accountId, String key, String fingerprint,
			PaymentInitiationResult original, AtomicInteger executions, CountDownLatch ready,
			CountDownLatch start) throws InterruptedException {
		ready.countDown();
		start.await();
		return idempotencyPort.resolve(accountId, key, fingerprint,
				() -> firstResult(original, executions));
	}

	private PaymentInitiationResult firstResult(PaymentInitiationResult original,
			AtomicInteger executions) {
		executions.incrementAndGet();
		return original;
	}
}
