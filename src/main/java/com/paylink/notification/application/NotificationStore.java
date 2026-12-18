package com.paylink.notification.application;

import java.time.Instant;
import java.util.List;
import java.util.Set;
import java.util.UUID;
import java.util.function.Consumer;

import com.paylink.contracts.notification.NotificationChannel;
import com.paylink.contracts.notification.NotificationRequestedEvent;
import com.paylink.contracts.payment.PaymentOutcomeEvent;

/** Durable boundary for creating and recording payment-outcome notifications. */
public interface NotificationStore {
	default List<StoredNotification> createForOutcome(PaymentOutcomeEvent event) {
		return createForOutcome(event, Set.of(NotificationChannel.SMS, NotificationChannel.PUSH));
	}

	List<StoredNotification> createForOutcome(PaymentOutcomeEvent event, Set<NotificationChannel> channels);

	List<StoredNotification> createForMessage(NotificationRequestedEvent event,
			Set<NotificationChannel> channels);

	List<StoredNotification> findByEventId(UUID eventId);

	List<StoredNotification> findByPaymentId(UUID paymentId);

	List<UUID> dueIds(Instant now);

	void tryDeliver(UUID id, Instant now, Consumer<StoredNotification> send);

	StoredNotification recordAttempt(UUID notificationId, Instant attemptedAt, boolean delivered,
			String failureReason);
}
