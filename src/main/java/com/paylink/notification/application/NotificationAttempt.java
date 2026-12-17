package com.paylink.notification.application;

import java.time.Instant;
import java.util.UUID;

/** Immutable audit view of one provider delivery attempt. */
public record NotificationAttempt(UUID attemptId, Instant attemptedAt, boolean delivered,
		String failureReason) {
}
