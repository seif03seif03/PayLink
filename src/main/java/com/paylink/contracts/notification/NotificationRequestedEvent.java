package com.paylink.contracts.notification;

import java.time.Instant;
import java.util.UUID;

/** Generic committed business notification; eventId is used for delivery deduplication. */
public record NotificationRequestedEvent(UUID eventId, UUID recipientAccountId,
		String templateCode, String message, Instant occurredAt) {
}
