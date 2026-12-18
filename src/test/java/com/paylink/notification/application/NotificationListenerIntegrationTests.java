package com.paylink.notification.application;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.math.BigDecimal;
import java.time.Instant;
import java.util.UUID;
import java.util.concurrent.CyclicBarrier;
import java.util.concurrent.Executors;
import java.util.concurrent.atomic.AtomicInteger;
import java.util.concurrent.TimeUnit;

import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.beans.factory.annotation.Qualifier;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.context.ApplicationEventPublisher;
import org.springframework.context.annotation.Import;
import org.springframework.scheduling.concurrent.ThreadPoolTaskExecutor;
import org.springframework.transaction.support.TransactionTemplate;

import com.paylink.PaylinkTestPorts;
import com.paylink.contracts.common.Money;
import com.paylink.contracts.notification.NotificationChannel;
import com.paylink.contracts.notification.NotificationRequestedEvent;
import com.paylink.contracts.payment.PaymentOutcomeEvent;
import com.paylink.contracts.payment.PaymentStatus;

@SpringBootTest(properties = {
		"paylink.notifications.mock.push-available=false",
		"paylink.notifications.mock.without-push=00000000-0000-0000-0000-000000000001" })
@Import(PaylinkTestPorts.class)
class NotificationListenerIntegrationTests {
	@Autowired private ApplicationEventPublisher publisher;
	@Autowired private TransactionTemplate transactions;
	@Autowired private NotificationStore store;
	@Autowired private NotificationListener listener;
	@Autowired @Qualifier("notificationExecutor") private ThreadPoolTaskExecutor executor;

	@Test
	void committedFailureSendsSmsEvenWhenPushProviderFails() throws Exception {
		var event = event(PaymentStatus.FAILED, UUID.randomUUID());
		transactions.executeWithoutResult(tx -> {
			publisher.publishEvent(event);
			assertTrue(store.findByEventId(event.eventId()).isEmpty());
		});
		drain();
		var rows = store.findByEventId(event.eventId());
		assertEquals(2, rows.size());
		for (var row : rows) {
			assertTrue(row.message().contains("Refused"));
			assertEquals(1, row.attempts().size());
			assertEquals(row.channel() == NotificationChannel.SMS
					? NotificationDeliveryStatus.DELIVERED : NotificationDeliveryStatus.PENDING_RETRY,
					row.status());
		}
	}

	@Test
	void rollbackAndUnknownDoNotSend() throws Exception {
		var rolledBack = event(PaymentStatus.COMPLETED, UUID.randomUUID());
		var unknown = event(PaymentStatus.UNKNOWN, UUID.randomUUID());
		var rolledBackAccountNotice = new NotificationRequestedEvent(UUID.randomUUID(),
				UUID.randomUUID(), "ACCOUNT_VERIFICATION_REJECTED", "Rejected", Instant.now());
		transactions.executeWithoutResult(tx -> {
			publisher.publishEvent(rolledBack);
			publisher.publishEvent(rolledBackAccountNotice);
			tx.setRollbackOnly();
		});
		transactions.executeWithoutResult(tx -> publisher.publishEvent(unknown));
		drain();
		assertTrue(store.findByEventId(rolledBack.eventId()).isEmpty());
		assertTrue(store.findByEventId(rolledBackAccountNotice.eventId()).isEmpty());
		assertTrue(store.findByEventId(unknown.eventId()).isEmpty());
	}

	@Test
	void committedAccountDecisionQueuesAndDeliversItsCustomerMessage() throws Exception {
		var event = new NotificationRequestedEvent(UUID.randomUUID(), UUID.randomUUID(),
				"ACCOUNT_VERIFICATION_REJECTED", "Your verification request was rejected.",
				Instant.now());

		transactions.executeWithoutResult(tx -> {
			publisher.publishEvent(event);
			assertTrue(store.findByEventId(event.eventId()).isEmpty());
		});
		drain();

		var rows = store.findByEventId(event.eventId());
		assertTrue(rows.stream().anyMatch(row -> row.channel() == NotificationChannel.SMS
				&& row.status() == NotificationDeliveryStatus.DELIVERED
				&& row.message().contains("verification request was rejected")));
	}

	@Test
	void alreadyCommittedEventWithoutPushTokenSendsOnlySms() throws Exception {
		var event = event(PaymentStatus.COMPLETED, new UUID(0, 1));
		publisher.publishEvent(event);
		drain();
		var rows = store.findByEventId(event.eventId());
		assertEquals(1, rows.size());
		assertEquals(NotificationChannel.SMS, rows.getFirst().channel());
		assertEquals(NotificationDeliveryStatus.DELIVERED, rows.getFirst().status());
	}

	@Test
	void duplicateEventsAndRepeatedPollsStopAfterFourPushFailures() throws Exception {
		var event = event(PaymentStatus.COMPLETED, UUID.randomUUID());
		publisher.publishEvent(event);
		publisher.publishEvent(event);
		drain();
		var now = Instant.now();
		for (int minute = 1; minute <= 5; minute++) {
			listener.deliverDue(now.plusSeconds(60L * minute));
		}
		var rows = store.findByEventId(event.eventId());
		assertEquals(2, rows.size());
		for (var row : rows) {
			boolean sms = row.channel() == NotificationChannel.SMS;
			assertEquals(sms ? 1 : 4, row.attempts().size());
			assertEquals(sms ? NotificationDeliveryStatus.DELIVERED
					: NotificationDeliveryStatus.UNDELIVERED, row.status());
		}
	}

	@Test
	void concurrentCreationAndRetryPerformOneDeliveryAtTheDeadline() throws Exception {
		var event = event(PaymentStatus.COMPLETED, UUID.randomUUID());
		var barrier = new CyclicBarrier(2);
		try (var pool = Executors.newFixedThreadPool(2)) {
			java.util.concurrent.Callable<Integer> create = () -> {
				barrier.await(5, TimeUnit.SECONDS);
				return store.createForOutcome(event).size();
			};
			var first = pool.submit(create);
			var second = pool.submit(create);
			assertEquals(2, first.get() + second.get());
			var id = store.findByEventId(event.eventId()).getFirst().notificationId();
			var now = Instant.ofEpochMilli(System.currentTimeMillis() + 1);
			store.recordAttempt(id, now, false, "offline");
			var calls = new AtomicInteger();
			store.tryDeliver(id, now.plusSeconds(59), row -> calls.incrementAndGet());
			assertEquals(0, calls.get());
			java.util.concurrent.Callable<Void> retry = () -> {
				barrier.await(5, TimeUnit.SECONDS);
				store.tryDeliver(id, now.plusSeconds(60), row -> calls.incrementAndGet());
				return null;
			};
			var a = pool.submit(retry);
			var b = pool.submit(retry);
			a.get();
			b.get();
			store.tryDeliver(id, now.plusSeconds(120), row -> calls.incrementAndGet());
			assertEquals(1, calls.get());
			var result = store.findByEventId(event.eventId()).getFirst();
			assertEquals(NotificationDeliveryStatus.DELIVERED, result.status());
			assertEquals(2, result.attempts().size());
		}
	}

	private void drain() throws Exception {
		executor.submit(() -> Thread.currentThread().getName()).get(5, TimeUnit.SECONDS);
	}

	private PaymentOutcomeEvent event(PaymentStatus status, UUID account) {
		return new PaymentOutcomeEvent(UUID.randomUUID(), UUID.randomUUID(), account, "PAY-123",
				status, Money.of(BigDecimal.TEN), Money.of(BigDecimal.ZERO), Money.of(BigDecimal.TEN),
				"Refused", Instant.now());
	}
}
