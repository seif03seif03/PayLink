package com.paylink.notification.infrastructure;

import java.time.Instant;
import java.util.UUID;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.Id;
import jakarta.persistence.Table;

/** JPA audit row for an individual notification-provider call. */
@Entity
@Table(name = "notification_delivery_attempt")
public class NotificationAttemptEntity {
	@Id
	@Column(name = "attempt_id", nullable = false, updatable = false)
	private UUID attemptId;

	@Column(name = "notification_id", nullable = false, updatable = false)
	private UUID notificationId;

	@Column(name = "attempted_at", nullable = false, updatable = false)
	private Instant attemptedAt;

	@Column(name = "delivered", nullable = false, updatable = false)
	private boolean delivered;

	@Column(name = "failure_reason", length = 500, updatable = false)
	private String failureReason;

	protected NotificationAttemptEntity() {
	}

	NotificationAttemptEntity(UUID notificationId, Instant attemptedAt, boolean delivered,
			String failureReason) {
		attemptId = UUID.randomUUID();
		this.notificationId = notificationId;
		this.attemptedAt = attemptedAt;
		this.delivered = delivered;
		this.failureReason = failureReason;
	}

	UUID attemptId() { return attemptId; }
	Instant attemptedAt() { return attemptedAt; }
	boolean delivered() { return delivered; }
	String failureReason() { return failureReason; }
}
