package com.paylink.payment.application;

import static org.awaitility.Awaitility.await;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.Mockito.doThrow;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.times;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import java.math.BigDecimal;
import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.util.Map;
import java.util.UUID;
import java.util.concurrent.Executors;
import java.util.concurrent.TimeUnit;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.beans.factory.annotation.Qualifier;
import org.springframework.scheduling.concurrent.ThreadPoolTaskExecutor;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.context.ApplicationEventPublisher;
import org.springframework.context.annotation.Import;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.transaction.PlatformTransactionManager;
import org.springframework.transaction.support.TransactionTemplate;

import com.paylink.PaylinkTestPorts;
import com.paylink.contracts.biller.BillerGatewayPort;
import com.paylink.contracts.biller.PaymentSubmission;
import com.paylink.contracts.biller.ProviderOutcome;
import com.paylink.contracts.biller.ProviderOutcomeType;
import com.paylink.contracts.common.Money;
import com.paylink.contracts.payment.PaymentOutcomeEvent;
import com.paylink.contracts.payment.PaymentResolution;
import com.paylink.contracts.payment.PaymentStatus;
import com.paylink.contracts.payment.PendingPaymentNotifications;
import com.paylink.contracts.payment.QuoteSnapshot;
import com.paylink.contracts.payment.ResolutionSource;
import com.paylink.notification.application.NotificationListener;
import com.paylink.notification.application.NotificationStore;
import com.paylink.payment.infrastructure.PaymentExecutionStore;

@SpringBootTest(properties = "spring.datasource.url=${execution.test.url:jdbc:h2:mem:execution;DB_CLOSE_DELAY=-1}")
@Import(PaylinkTestPorts.class)
class PaymentExecutionTests {
	@Autowired JdbcTemplate db;
	@Autowired PlatformTransactionManager manager;
	@Autowired ApplicationEventPublisher publisher;
	@Autowired NotificationStore notifications;
	@Autowired NotificationListener listener;
	@Autowired PendingPaymentNotifications pending;
	@Autowired @Qualifier("notificationExecutor") ThreadPoolTaskExecutor worker;
	private final Clock clock = mock(Clock.class);
	private final PaymentFundingService funding = mock(PaymentFundingService.class);
	private final BillerGatewayPort gateway = mock(BillerGatewayPort.class);
	private final ApplicationEventPublisher events = mock(ApplicationEventPublisher.class);
	// The notification executor uses the system clock. Simulate a settlement old enough for recovery.
	private final Instant start = Instant.now().minusSeconds(90).truncatedTo(java.time.temporal.ChronoUnit.SECONDS);
	private final UUID id = UUID.randomUUID();
	private final String ref = "PAY-" + id;
	private final Map<String, String> inputs = Map.of("meter", "123");
	private final Money amount = Money.of(BigDecimal.TEN);
	private final QuoteSnapshot quote = new QuoteSnapshot(UUID.randomUUID(), UUID.randomUUID(), null,
			UUID.randomUUID(), "ElectroCo", "electric", BillInquiryService.fingerprint(inputs),
			amount, Money.of(BigDecimal.ONE), Money.of(BigDecimal.valueOf(11)), "rule", start, start.plusSeconds(300));
	private PaymentExecutionStore store;
	private PaymentExecutionService service;

	@BeforeEach
	void setup() {
		when(clock.instant()).thenReturn(start);
		store = new PaymentExecutionStore(db, clock, mock(com.paylink.contracts.audit.AuditPort.class));
		service = new PaymentExecutionService(store, manager, gateway, funding, events, clock);
		new TransactionTemplate(manager).executeWithoutResult(tx -> {
			store.prepare(id, quote);
			store.enqueue(new PaymentInitiationResult(id, "PAY-" + id, PaymentStatus.FUNDS_HELD, null), quote, inputs);
		});
	}

	@Test
	void recoversAMissedFailureNotificationWithoutReleasingAgain() throws Exception {
		// The mock event publisher simulates a process stopping before the delivery listener runs.
		when(gateway.submit(any())).thenReturn(new ProviderOutcome(ProviderOutcomeType.FAILED, "b1", "Refused"));
		service.process(ref);
		assertEquals(PaymentStatus.REFUNDED, store.findById(id).orElseThrow().status());
		assertTrue(notifications.findByEventId(id).isEmpty());

		listener.poll();
		var first = worker.submit(() -> notifications.findByEventId(id)).get(5, TimeUnit.SECONDS);
		assertEquals(2, first.size());
		listener.poll();
		var rows = worker.submit(() -> notifications.findByEventId(id)).get(5, TimeUnit.SECONDS);
		assertEquals(first, rows);
		for (var row : rows) {
			assertTrue(row.message().contains("Refused"));
			assertEquals(1, row.attempts().size());
		}
		verify(funding).applyDefinitiveOutcome(any(), any(), any());
		assertEquals(0, db.queryForObject("select count(*) from payment_execution "
				+ "where payment_id=? and notification_due_at is not null", Integer.class, id));
	}

	@Test
	void anUnacknowledgedRecoveryClaimExpiresAndKeepsTheSameEventIdentity() {
		when(gateway.submit(any())).thenReturn(new ProviderOutcome(ProviderOutcomeType.COMPLETED, "b1", null));
		service.process(ref);
		assertTrue(pending.claimDue(start.plusSeconds(59)).stream().noneMatch(row -> id.equals(row.eventId())));
		var event = pending.claimDue(start.plusSeconds(60)).stream()
				.filter(row -> id.equals(row.eventId())).findFirst().orElseThrow();
		assertEquals(PaymentStatus.COMPLETED, event.status());
		assertEquals(quote.accountId(), event.accountId());
		assertEquals(quote.totalAmount(), event.totalAmount());
		assertTrue(pending.claimDue(start.plusSeconds(119)).stream().noneMatch(row -> id.equals(row.eventId())));
		assertTrue(pending.claimDue(start.plusSeconds(120)).contains(event));
		pending.markQueued(id);
		assertFalse(pending.claimDue(start.plusSeconds(180)).contains(event));
	}

	@Test
	void aFailedClaimYieldsItsQueuePositionBeforeRetrying() {
		var unavailable = mock(PaymentExecutionService.class);
		doThrow(new IllegalStateException("temporary failure")).when(unavailable).process(ref);
		assertTrue(store.due().contains(ref));
		new PaymentExecutionWorker(store, unavailable).poll();
		await().atMost(Duration.ofSeconds(3)).until(() -> !store.due().contains(ref));
		assertEquals(PaymentStatus.FUNDS_HELD, store.findById(id).orElseThrow().status());
		when(clock.instant()).thenReturn(start.plusSeconds(5));
		assertTrue(store.due().contains(ref));
	}

	@Test
	void failedWalletCaptureRetriesPersistedDecisionWithoutAnotherSubmission() throws Exception {
		service = new PaymentExecutionService(store, manager, gateway, funding, publisher, clock);
		when(gateway.submit(any())).thenReturn(new ProviderOutcome(ProviderOutcomeType.COMPLETED, "b1", null));
		doThrow(new IllegalStateException("wallet offline")).doNothing().when(funding)
				.applyDefinitiveOutcome(any(), any(), any());
		assertThrows(IllegalStateException.class, () -> service.process(ref));
		assertEquals(PaymentStatus.SENT_TO_BILLER, store.findById(id).orElseThrow().status());
		assertTrue(notifications.findByEventId(id).isEmpty());
		assertFalse(store.due().contains(ref));
		service.process(ref);
		verify(funding).applyDefinitiveOutcome(any(), any(), any());
		when(clock.instant()).thenReturn(start.plusSeconds(5));
		assertTrue(store.due().contains(ref));
		service.process(ref);
		service.process(ref);
		verify(gateway).submit(any());
		assertEquals(PaymentStatus.COMPLETED, store.findById(id).orElseThrow().status());
		var rows = worker.submit(() -> notifications.findByEventId(id)).get(5, TimeUnit.SECONDS);
		assertEquals(2, rows.size());
		for (var row : rows) {
			assertTrue(row.message().contains("ElectroCo"));
			assertEquals(1, row.attempts().size());
		}
	}

	@Test
	void interruptedSubmissionClaimIsNotResubmittedAndKeepsFundsHeld() {
		new TransactionTemplate(manager).executeWithoutResult(tx -> {
			var job = store.lock(ref);
			store.transition(job.id(), PaymentStatus.FUNDS_HELD, PaymentStatus.SENT_TO_BILLER,
					"Submission claimed");
			store.schedule(job.id(), start.plusSeconds(10));
		});
		when(clock.instant()).thenReturn(start.plusSeconds(10));
		service.process(ref);
		assertEquals(PaymentStatus.UNKNOWN, store.findById(id).orElseThrow().status());
		verify(gateway, never()).submit(any());
		verify(funding, never()).applyDefinitiveOutcome(any(), any(), any());
	}

	@Test
	void pendingWithoutCallbackTimesOutThenStatusQueryCompletes() {
		when(gateway.submit(any())).thenReturn(new ProviderOutcome(ProviderOutcomeType.PENDING, "p", null));
		when(gateway.queryStatus(ref)).thenReturn(new ProviderOutcome(ProviderOutcomeType.COMPLETED, "p", null));
		service.process(ref);
		when(clock.instant()).thenReturn(start.plusSeconds(10));
		service.process(ref);
		assertEquals(PaymentStatus.UNKNOWN, store.findById(id).orElseThrow().status());
		when(clock.instant()).thenReturn(start.plusSeconds(70));
		service.process(ref);
		service.resolve(new PaymentResolution(ref, "late-" + id, ResolutionSource.CALLBACK,
				ProviderOutcomeType.FAILED, "p", "late", start.plusSeconds(71)));
		verify(gateway).submit(any());
		verify(gateway).queryStatus(ref);
		verify(funding).applyDefinitiveOutcome(any(), any(), any());
		assertEquals(PaymentStatus.COMPLETED, store.findById(id).orElseThrow().status());
	}

	@Test
	void timeoutQueriesAtOneFiveAndFifteenThenWaitsForReconciliation() {
		when(gateway.submit(any())).thenThrow(new IllegalStateException("timeout"));
		when(gateway.queryStatus(ref)).thenReturn(new ProviderOutcome(ProviderOutcomeType.UNKNOWN, null, null));
		service.process(ref);
		verify(gateway).submit(new PaymentSubmission(id, ref, quote.serviceId(), inputs, amount));
		for (int seconds : new int[] {59, 60, 299, 300, 899, 900, 3600}) {
			when(clock.instant()).thenReturn(start.plusSeconds(seconds));
			service.process(ref);
			verify(gateway, times(seconds < 60 ? 0 : seconds < 300 ? 1 : seconds < 900 ? 2 : 3)).queryStatus(ref);
		}
		assertEquals(PaymentStatus.UNKNOWN, store.findById(id).orElseThrow().status());
		verify(funding, never()).applyDefinitiveOutcome(any(), any(), any());
		service.resolve(new PaymentResolution(ref, "file-" + id, ResolutionSource.RECONCILIATION,
				ProviderOutcomeType.FAILED, null, "refused", start.plusSeconds(3600)));
		assertEquals(PaymentStatus.REFUNDED, store.findByReference(ref).orElseThrow().status());
		verify(funding).applyDefinitiveOutcome(any(), org.mockito.ArgumentMatchers.eq(ProviderOutcomeType.FAILED),
				org.mockito.ArgumentMatchers.eq("refused"));
		verify(events).publishEvent(any(PaymentOutcomeEvent.class));
	}

	@Test
	void concurrentWorkersAndCallbacksSettleOnce() throws Exception {
		when(gateway.submit(any())).thenReturn(new ProviderOutcome(ProviderOutcomeType.PENDING, "b1", null));
		var callback = new PaymentResolution(ref, "cb-" + id, ResolutionSource.CALLBACK,
				ProviderOutcomeType.COMPLETED, "b1", null, start);
		try (var pool = Executors.newFixedThreadPool(2)) {
			var first = pool.submit(() -> service.process(ref));
			var second = pool.submit(() -> service.process(ref));
			first.get();
			second.get();
			var a = pool.submit(() -> service.resolve(callback));
			var b = pool.submit(() -> service.resolve(callback));
			a.get();
			b.get();
		}
		verify(gateway).submit(any());
		verify(funding).applyDefinitiveOutcome(any(), any(), any());
		verify(events).publishEvent(any(PaymentOutcomeEvent.class));
		assertEquals(PaymentStatus.COMPLETED, store.findById(id).orElseThrow().status());
	}
}
