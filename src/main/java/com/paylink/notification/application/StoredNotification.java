package com.paylink.notification.application;

import java.time.Instant;
import java.util.List;
import java.util.UUID;

import com.paylink.contracts.notification.NotificationChannel;

/** Immutable notification work item and its channel-specific delivery history. */
public record StoredNotification(UUID notificationId, UUID eventId, UUID recipientAccountId,
		NotificationChannel channel, String templateCode, String message,
		NotificationDeliveryStatus status, Instant createdAt, List<NotificationAttempt> attempts) {
}
