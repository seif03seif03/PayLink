package com.paylink.fraud.application;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.math.BigDecimal;
import java.time.Clock;
import java.time.Instant;
import java.time.ZoneOffset;
import java.util.ArrayList;
import java.util.List;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.ConcurrentMap;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicInteger;
import java.util.concurrent.atomic.AtomicReference;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.test.context.TestConfiguration;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Import;
import org.springframework.context.annotation.Primary;

import com.paylink.contracts.account.AccountPort;
import com.paylink.contracts.account.AccountSnapshot;
import com.paylink.contracts.account.AccountStatus;
import com.paylink.contracts.account.AccountType;
import com.paylink.contracts.account.VerificationLevel;
import com.paylink.contracts.common.Money;
import com.paylink.contracts.fraud.FraudCheckRequest;
import com.paylink.fraud.domain.PaymentAttempt;
import com.paylink.fraud.domain.PaymentAttemptRepository;

@SpringBootTest(properties = {
	"spring.datasource.url=${fraud.test.datasource-url:jdbc:h2:mem:fraud-test;MODE=PostgreSQL;DB_CLOSE_DELAY=-1}",
	"spring.datasource.username=${fraud.test.datasource-username:sa}",
	"spring.datasource.password=${fraud.test.datasource-password:}"
})
@Import({PaymentAttemptPersistenceIntegrationTests.AccountPortConfiguration.class,
		PaymentAttemptPersistenceIntegrationTests.FixedClockConfiguration.class})
class PaymentAttemptPersistenceIntegrationTests {
	private static final UUID ACCOUNT_ID = UUID.randomUUID();
	private static final UUID PAYMENT_ID = UUID.randomUUID();
	private static final String ATTEMPT_ID = "persisted-attempt-001";

	@Autowired
	private PaymentAttemptService attemptService;

	@Autowired
	private PaymentAttemptRepository attemptRepository;

	@Autowired
	private TestAccountPort accountPort;

	@Autowired
	private TestClock clock;

	@BeforeEach
	void clearAttempts() {
		attemptRepository.deleteAllInBatch();
		accountPort.reset();
		clock.set(Instant.parse("2026-12-13T12:00:00Z"));
	}

	@Test
	void persistsAttemptDetailsAndAccountStatus() {
		PaymentAttemptDecision decision = attemptService.recordFirstSeen(request());

		PaymentAttempt stored = attemptRepository.findById(ATTEMPT_ID).orElseThrow();
		assertTrue(decision.permitted());
		assertEquals(ACCOUNT_ID, stored.getAccountId());
		assertEquals(PAYMENT_ID, stored.getPaymentId());
		assertEquals(money("120.75"), stored.getTotalAmount());
		assertEquals(AccountStatus.ACTIVE, stored.getAccountStatus());
		assertEquals(Instant.parse("2026-12-13T12:00:00Z"), stored.getAttemptedAt());
	}

	@Test
	void rejectedAccountAttemptIsStillCommittedToPersistence() {
		accountPort.setStatus(ACCOUNT_ID, AccountStatus.BLOCKED);

		PaymentAttemptDecision decision = attemptService.recordFirstSeen(request());

		PaymentAttempt stored = attemptRepository.findById(ATTEMPT_ID).orElseThrow();
		assertFalse(decision.permitted());
		assertEquals("ACCOUNT_BLOCKED", decision.rejectionReason());
		assertEquals(AccountStatus.BLOCKED, stored.getAccountStatus());
		assertEquals("ACCOUNT_BLOCKED", stored.getRejectionReason());
	}

	@Test
	void sixthAttemptWithinSixtySecondsIsRejectedAndBlocksForTenMinutes() {
		List<PaymentAttemptDecision> decisions = new ArrayList<>();
		for (int attempt = 1; attempt <= 6; attempt++) {
			decisions.add(attemptService.recordFirstSeen(request("velocity-" + attempt)));
		}

		assertEquals(5, decisions.stream().filter(PaymentAttemptDecision::permitted).count());
		assertFalse(decisions.get(5).permitted());
		assertEquals("VELOCITY_LIMIT_EXCEEDED", decisions.get(5).rejectionReason());
		assertEquals(1, accountPort.blockCalls.get());
		assertEquals(clock.instant().plusSeconds(600), accountPort.blockedUntil(ACCOUNT_ID));
		assertEquals(6, attemptRepository.count());
		assertEquals("VELOCITY_LIMIT_EXCEEDED", attemptRepository.findById("velocity-6")
				.orElseThrow().getRejectionReason());
	}

	@Test
	void attemptsAtTheSixtySecondBoundaryAreOutsideTheSlidingWindow() {
		UUID boundaryAccount = UUID.randomUUID();
		for (int attempt = 1; attempt <= 5; attempt++) {
			assertTrue(attemptService.recordFirstSeen(request(boundaryAccount,
					"boundary-before-" + attempt))
					.permitted());
		}

		clock.set(clock.instant().plusSeconds(60));

		PaymentAttemptDecision boundary = attemptService.recordFirstSeen(
				request(boundaryAccount, "boundary-at"));

		assertTrue(boundary.permitted());
		assertEquals(0, accountPort.blockCalls.get());
	}

	@Test
	void attemptJustInsideSixtySecondWindowStillCounts() {
		UUID windowAccount = UUID.randomUUID();
		for (int attempt = 1; attempt <= 5; attempt++) {
			assertTrue(attemptService.recordFirstSeen(request(windowAccount,
					"inside-before-" + attempt)).permitted());
		}
		clock.set(clock.instant().plusSeconds(59));

		PaymentAttemptDecision sixth = attemptService.recordFirstSeen(
				request(windowAccount, "inside-sixth"));

		assertFalse(sixth.permitted());
		assertEquals("VELOCITY_LIMIT_EXCEEDED", sixth.rejectionReason());
	}

	@Test
	void concurrentAttemptsCannotExceedFiveApprovalsForOneAccount() throws Exception {
		int submissions = 8;
		UUID concurrentAccount = UUID.randomUUID();
		CountDownLatch ready = new CountDownLatch(submissions);
		CountDownLatch start = new CountDownLatch(1);
		ExecutorService executor = Executors.newFixedThreadPool(submissions);
		try {
			List<Future<PaymentAttemptDecision>> results = new ArrayList<>();
			for (int attempt = 1; attempt <= submissions; attempt++) {
				String attemptId = "concurrent-" + attempt;
				results.add(executor.submit(() -> {
					ready.countDown();
					assertTrue(start.await(5, TimeUnit.SECONDS));
					return attemptService.recordFirstSeen(request(concurrentAccount, attemptId));
				}));
			}
			assertTrue(ready.await(5, TimeUnit.SECONDS));
			start.countDown();
			long approved = 0;
			for (Future<PaymentAttemptDecision> result : results) {
				if (result.get(15, TimeUnit.SECONDS).permitted()) {
					approved++;
				}
			}

			assertEquals(5, approved);
			assertEquals(1, accountPort.blockCalls.get());
			assertEquals(submissions, attemptRepository.count());
		} finally {
			start.countDown();
			executor.shutdownNow();
		}
	}

	private FraudCheckRequest request() {
		return new FraudCheckRequest(ACCOUNT_ID, PAYMENT_ID, money("120.75"), ATTEMPT_ID);
	}

	private FraudCheckRequest request(String attemptId) {
		return request(ACCOUNT_ID, attemptId);
	}

	private FraudCheckRequest request(UUID accountId, String attemptId) {
		return new FraudCheckRequest(accountId, UUID.randomUUID(), money("120.75"), attemptId);
	}

	private static Money money(String amount) {
		return Money.of(new BigDecimal(amount));
	}

	@TestConfiguration(proxyBeanMethods = false)
	static class AccountPortConfiguration {
		@Bean
		@Primary
		TestAccountPort testSpecificAccountPort() {
			return new TestAccountPort();
		}
	}

	@TestConfiguration(proxyBeanMethods = false)
	static class FixedClockConfiguration {
		@Bean
		@Primary
		TestClock fixedAttemptClock() {
			return new TestClock(Instant.parse("2026-12-13T12:00:00Z"));
		}
	}

	static class TestClock extends Clock {
		private final AtomicReference<Instant> current;

		TestClock(Instant initialInstant) {
			this.current = new AtomicReference<>(initialInstant);
		}

		void set(Instant instant) {
			current.set(instant);
		}

		@Override
		public ZoneOffset getZone() {
			return ZoneOffset.UTC;
		}

		@Override
		public Clock withZone(java.time.ZoneId zone) {
			return Clock.fixed(instant(), zone);
		}

		@Override
		public Instant instant() {
			return current.get();
		}
	}

	static class TestAccountPort implements AccountPort {
		private final ConcurrentMap<UUID, AccountStatus> statuses = new ConcurrentHashMap<>();
		private final ConcurrentMap<UUID, Instant> blockedUntil = new ConcurrentHashMap<>();
		private final AtomicInteger blockCalls = new AtomicInteger();

		void reset() {
			statuses.clear();
			blockedUntil.clear();
			blockCalls.set(0);
		}

		void setStatus(UUID accountId, AccountStatus status) {
			statuses.put(accountId, status);
		}

		Instant blockedUntil(UUID accountId) {
			return blockedUntil.get(accountId);
		}

		@Override
		public AccountSnapshot findRequired(UUID accountId) {
			return new AccountSnapshot(accountId, AccountType.CUSTOMER, statuses.getOrDefault(accountId,
					AccountStatus.ACTIVE), VerificationLevel.BASIC, blockedUntil.get(accountId));
		}

		@Override
		public void blockUntil(UUID accountId, Instant blockedUntil, String reason,
				String operationId) {
			assertNotNull(reason);
			statuses.put(accountId, AccountStatus.BLOCKED);
			this.blockedUntil.put(accountId, blockedUntil);
			blockCalls.incrementAndGet();
		}
	}
}
