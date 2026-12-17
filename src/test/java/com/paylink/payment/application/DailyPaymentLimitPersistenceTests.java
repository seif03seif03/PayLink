package com.paylink.payment.application;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.math.BigDecimal;
import java.time.Instant;
import java.util.ArrayList;
import java.util.List;
import java.util.UUID;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;
import java.util.concurrent.TimeUnit;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.context.annotation.Import;
import org.springframework.transaction.support.TransactionTemplate;

import com.paylink.PaylinkTestPorts;
import com.paylink.contracts.common.Money;
import com.paylink.contracts.payment.DailyPaymentLimitPort;
import com.paylink.payment.domain.PaymentLimitReservationStatus;
import com.paylink.payment.infrastructure.DailyPaymentLimitReservationRepository;

@SpringBootTest(properties = {
	"spring.datasource.url=${daily.limit.test.datasource-url:jdbc:h2:mem:daily-limit-test;MODE=PostgreSQL;DB_CLOSE_DELAY=-1}",
	"spring.datasource.username=${daily.limit.test.datasource-username:sa}",
	"spring.datasource.password=${daily.limit.test.datasource-password:}"
})
@Import(PaylinkTestPorts.class)
class DailyPaymentLimitPersistenceTests {
	private static final Instant DAY_START = Instant.parse("2026-12-13T22:00:00Z");
	private static final Instant DAY_END = Instant.parse("2026-12-14T22:00:00Z");
	private static final Money DAILY_LIMIT = money("5000.00");

	@Autowired
	private DailyPaymentLimitPort dailyLimits;

	@Autowired
	private DailyPaymentLimitReservationRepository reservationRepository;

	@BeforeEach
	void clearReservations() {
		reservationRepository.deleteAllInBatch();
	}

	@Test
	void staleReleaseCannotUndoAnotherTransactionsCommit(@Autowired TransactionTemplate transactions) {
		String operation = "concurrent-commit";
		assertTrue(dailyLimits.reserve(UUID.randomUUID(), operation, DAILY_LIMIT, DAILY_LIMIT, DAY_START, DAY_END));
		transactions.executeWithoutResult(tx -> {
			assertEquals(PaymentLimitReservationStatus.RESERVED,
					reservationRepository.findById(operation).orElseThrow().getStatus());
			java.util.concurrent.CompletableFuture.runAsync(() -> dailyLimits.commit(operation))
					.orTimeout(5, TimeUnit.SECONDS).join();
			dailyLimits.release(operation);
		});
		assertEquals(PaymentLimitReservationStatus.COMMITTED,
				reservationRepository.findById(operation).orElseThrow().getStatus());
	}

	@Test
	void staleCommitCannotRestoreAReleasedReservation(@Autowired TransactionTemplate transactions) {
		String operation = "concurrent-release";
		assertTrue(dailyLimits.reserve(UUID.randomUUID(), operation, DAILY_LIMIT, DAILY_LIMIT, DAY_START, DAY_END));
		assertThrows(IllegalStateException.class, () -> transactions.executeWithoutResult(tx -> {
			assertEquals(PaymentLimitReservationStatus.RESERVED,
					reservationRepository.findById(operation).orElseThrow().getStatus());
			java.util.concurrent.CompletableFuture.runAsync(() -> dailyLimits.release(operation))
					.orTimeout(5, TimeUnit.SECONDS).join();
			dailyLimits.commit(operation);
		}));
		assertEquals(PaymentLimitReservationStatus.RELEASED,
				reservationRepository.findById(operation).orElseThrow().getStatus());
	}

	@Test
	void reservesOnceAndReleaseOrCommitUpdatesDailyUsage() {
		UUID accountId = UUID.randomUUID();
		assertTrue(dailyLimits.reserve(accountId, "first", money("4900.00"),
				DAILY_LIMIT, DAY_START, DAY_END));
		assertFalse(dailyLimits.reserve(accountId, "second", money("200.00"),
				DAILY_LIMIT, DAY_START, DAY_END));

		dailyLimits.release("first");
		assertTrue(dailyLimits.reserve(accountId, "second", money("200.00"),
				DAILY_LIMIT, DAY_START, DAY_END));
		dailyLimits.commit("second");

		assertFalse(dailyLimits.reserve(accountId, "third", money("4801.00"),
				DAILY_LIMIT, DAY_START, DAY_END));
	}

	@Test
	void exactReservationReplayDoesNotDoubleCount() {
		UUID accountId = UUID.randomUUID();
		assertTrue(dailyLimits.reserve(accountId, "same-operation", money("3000.00"),
				DAILY_LIMIT, DAY_START, DAY_END));

		assertTrue(dailyLimits.reserve(accountId, "same-operation", money("3000.00"),
				DAILY_LIMIT, DAY_START, DAY_END));
		assertFalse(dailyLimits.reserve(accountId, "another-operation", money("2500.00"),
				DAILY_LIMIT, DAY_START, DAY_END));
	}

	@Test
	void concurrentReservationsCannotExceedDailyLimitForNewAccount() throws Exception {
		UUID accountId = UUID.randomUUID();
		int submissions = 8;
		CountDownLatch ready = new CountDownLatch(submissions);
		CountDownLatch start = new CountDownLatch(1);
		ExecutorService executor = Executors.newFixedThreadPool(submissions);
		try {
			List<Future<Boolean>> results = new ArrayList<>();
			for (int attempt = 1; attempt <= submissions; attempt++) {
				String operationId = "concurrent-limit-" + attempt;
				results.add(executor.submit(() -> {
					ready.countDown();
					assertTrue(start.await(5, TimeUnit.SECONDS));
					return dailyLimits.reserve(accountId, operationId, money("1000.00"),
							DAILY_LIMIT, DAY_START, DAY_END);
				}));
			}
			assertTrue(ready.await(5, TimeUnit.SECONDS));
			start.countDown();
			long accepted = 0;
			for (Future<Boolean> result : results) {
				if (result.get(15, TimeUnit.SECONDS)) {
					accepted++;
				}
			}
			assertEquals(5, accepted);
		} finally {
			start.countDown();
			executor.shutdownNow();
		}
	}

	private static Money money(String amount) {
		return Money.of(new BigDecimal(amount));
	}
}
