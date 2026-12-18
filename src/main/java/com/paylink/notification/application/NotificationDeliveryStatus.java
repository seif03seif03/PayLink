package com.paylink.notification.application;

/** State of one channel-specific notification delivery. */
public enum NotificationDeliveryStatus {
	PENDING, PENDING_RETRY, DELIVERED, UNDELIVERED
}
