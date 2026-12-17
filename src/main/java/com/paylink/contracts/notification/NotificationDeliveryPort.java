package com.paylink.contracts.notification;

/** Implemented by provider adapters; delivery retry is separate from payment state. */
public interface NotificationDeliveryPort {
	void deliver(NotificationRequest request);
}
