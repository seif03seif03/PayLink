package com.paylink.notification.application;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.math.BigDecimal;
import java.time.Instant;
import java.util.List;
import java.util.UUID;
import java.util.concurrent.CompletableFuture;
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

@SpringBootTest
@Import(PaylinkTestPorts.class)
class NotificationPersistenceIntegrationTests {
	@Autowired
	private NotificationStore notificationStore;

	@Test
	void findsAllNotificationsForPaymentRatherThanConfusingPaymentAndEventIds() {
		var first = completedEvent();
		var second = new PaymentOutcomeEvent(UUID.randomUUID(), first.paymentId(), first.accountId(),
				first.paymentReference(), first.status(), first.billAmount(), first.feeAmount(), first.totalAmount(),
				null, first.occurredAt());
		var other = completedEvent();
		notificationStore.createForOutcome(first);
		notificationStore.createForOutcome(second);
		notificationStore.createForOutcome(other);
		var results = notificationStore.findByPaymentId(first.paymentId());
		assertEquals(4, results.size());
		assertTrue(results.stream().allMatch(row -> row.eventId().equals(first.eventId())
				|| row.eventId().equals(second.eventId())));
	}

	@Test
	void longProviderReasonStillCreatesBothFailureNotifications() {
		var original = completedEvent();
		var failure = new PaymentOutcomeEvent(original.eventId(), original.paymentId(), original.accountId(),
				original.paymentReference(), PaymentStatus.FAILED, original.billAmount(), original.feeAmount(),
				original.totalAmount(), "Declined " + "x".repeat(3000), original.occurredAt());
		var rows = notificationStore.createForOutcome(failure);
		assertEquals(2, rows.size());
		for (var row : rows) {
			assertTrue(row.message().contains(original.paymentReference()));
			assertTrue(row.message().contains("Declined"));
			assertTrue(row.message().length() <= 2000);
		}
	}

	@Test
	void commitReturnsBeforeBothMockDeliveries(@Autowired ApplicationEventPublisher publisher,
			@Autowired TransactionTemplate transactions,
			@Qualifier("notificationExecutor") @Autowired ThreadPoolTaskExecutor worker) throws Exception {
		var event = completedEvent();
		var release = new CompletableFuture<Void>();
		worker.execute(() -> release.orTimeout(10, TimeUnit.SECONDS).join());
		try {
			transactions.executeWithoutResult(tx -> publisher.publishEvent(event));
			assertTrue(notificationStore.findByEventId(event.eventId()).isEmpty());
		} finally {
			release.complete(null);
		}
		var rows = worker.submit(() -> notificationStore.findByEventId(event.eventId()))
				.get(5, TimeUnit.SECONDS);
		assertEquals(2, rows.size());
		for (var row : rows) {
			assertEquals(NotificationDeliveryStatus.DELIVERED, row.status());
			assertEquals(1, row.attempts().size());
			assertTrue(row.attempts().getFirst().delivered());
		}
	}

	@Test
	void createsIndependentlyTrackedSmsAndPushNotificationsForCompletedPayment() {
		PaymentOutcomeEvent event = completedEvent();

		List<StoredNotification> notifications = notificationStore.createForOutcome(event);

		assertEquals(2, notifications.size());
		assertTrue(notifications.stream().anyMatch(notification -> notification.channel()
				== NotificationChannel.SMS));
		assertTrue(notifications.stream().anyMatch(notification -> notification.channel()
				== NotificationChannel.PUSH));
		assertTrue(notifications.stream().allMatch(notification -> notification.eventId()
				.equals(event.eventId())));
		assertTrue(notifications.stream().allMatch(notification -> notification.message()
				.contains(event.paymentReference())));
		assertTrue(notifications.stream().allMatch(notification -> notification.attempts().isEmpty()));
	}

	@Test
	void duplicateOutcomeEventDoesNotCreateMoreDeliveryRecords() {
		PaymentOutcomeEvent event = completedEvent();

		notificationStore.createForOutcome(event);
		List<StoredNotification> duplicate = notificationStore.createForOutcome(event);

		assertTrue(duplicate.isEmpty());
		assertEquals(2, notificationStore.findByEventId(event.eventId()).size());
	}

	@Test
	void queuesAndDeduplicatesAccountNotificationMessages() {
		var event = new NotificationRequestedEvent(UUID.randomUUID(), UUID.randomUUID(),
				"ACCOUNT_VERIFICATION_REJECTED", "Your verification request was rejected.",
				Instant.parse("2026-12-16T09:00:00Z"));

		var first = notificationStore.createForMessage(event, java.util.Set.of(NotificationChannel.SMS));
		var duplicate = notificationStore.createForMessage(event, java.util.Set.of(NotificationChannel.SMS));

		assertEquals(1, first.size());
		assertEquals("Your verification request was rejected.", first.getFirst().message());
		assertEquals(event.recipientAccountId(), first.getFirst().recipientAccountId());
		assertTrue(duplicate.isEmpty());
	}

	@Test
	void recordsDeliveryAttemptsWithoutChangingThePaymentOutcome() {
		StoredNotification notification = notificationStore.createForOutcome(completedEvent()).getFirst();

		StoredNotification afterFailure = notificationStore.recordAttempt(notification.notificationId(),
				Instant.parse("2026-12-16T10:00:00Z"), false, "provider unavailable");

		assertEquals(NotificationDeliveryStatus.PENDING_RETRY, afterFailure.status());
		assertEquals(1, afterFailure.attempts().size());
		assertFalse(afterFailure.attempts().getFirst().delivered());
		assertEquals("provider unavailable", afterFailure.attempts().getFirst().failureReason());
	}

	private PaymentOutcomeEvent completedEvent() {
		return new PaymentOutcomeEvent(UUID.randomUUID(), UUID.randomUUID(), UUID.randomUUID(),
				"PAY-" + UUID.randomUUID(), PaymentStatus.COMPLETED, Money.of(new BigDecimal("100.00")),
				Money.of(new BigDecimal("2.50")), Money.of(new BigDecimal("102.50")), null,
				Instant.parse("2026-12-16T09:00:00Z"));
	}
}
