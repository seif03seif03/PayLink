package com.paylink.contracts.notification;

import java.util.UUID;

public record NotificationRequest(UUID notificationId, UUID recipientAccountId,
		NotificationChannel channel, String templateCode, String renderedMessage) {
}
