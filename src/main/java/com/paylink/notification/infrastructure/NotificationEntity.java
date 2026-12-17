package com.paylink.notification.infrastructure;

import java.time.Instant;
import java.util.UUID;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.Id;
import jakarta.persistence.Table;
import jakarta.persistence.UniqueConstraint;

import com.paylink.contracts.notification.NotificationChannel;
import com.paylink.notification.application.NotificationDeliveryStatus;

/** JPA storage for one independently deliverable customer channel. */
@Entity
@Table(name = "notification", uniqueConstraints = @UniqueConstraint(columnNames = { "event_id",
		"channel" }))
public class NotificationEntity {
	static final int MAX_MESSAGE_LENGTH = 2000;

	@Id
	@Column(name = "notification_id", nullable = false, updatable = false)
	private UUID notificationId;

	@Column(name = "event_id", nullable = false, updatable = false)
	private UUID eventId;

	@Column(name = "payment_id", nullable = false, updatable = false)
	private UUID paymentId;

	@Column(name = "recipient_account_id", nullable = false, updatable = false)
	private UUID recipientAccountId;

	@Enumerated(EnumType.STRING)
	@Column(name = "channel", nullable = false, length = 10, updatable = false)
	private NotificationChannel channel;

	@Column(name = "template_code", nullable = false, length = 100, updatable = false)
	private String templateCode;

	@Column(name = "rendered_message", nullable = false, length = MAX_MESSAGE_LENGTH, updatable = false)
	private String renderedMessage;

	@Enumerated(EnumType.STRING)
	@Column(name = "delivery_status", nullable = false, length = 20)
	private NotificationDeliveryStatus deliveryStatus;

	@Column(name = "created_at", nullable = false, updatable = false)
	private Instant createdAt;

	@Column(name = "next_attempt_at")
	private Instant nextAttemptAt;

	protected NotificationEntity() {
	}

	NotificationEntity(UUID eventId, UUID paymentId, UUID recipientAccountId,
			NotificationChannel channel, String templateCode, String renderedMessage, Instant createdAt) {
		notificationId = UUID.randomUUID();
		this.eventId = eventId;
		this.paymentId = paymentId;
		this.recipientAccountId = recipientAccountId;
		this.channel = channel;
		this.templateCode = templateCode;
		this.renderedMessage = renderedMessage;
		deliveryStatus = NotificationDeliveryStatus.PENDING;
		this.createdAt = createdAt;
		nextAttemptAt = createdAt;
	}

	UUID notificationId() { return notificationId; }
	UUID eventId() { return eventId; }
	UUID recipientAccountId() { return recipientAccountId; }
	NotificationChannel channel() { return channel; }
	String templateCode() { return templateCode; }
	String renderedMessage() { return renderedMessage; }
	NotificationDeliveryStatus deliveryStatus() { return deliveryStatus; }
	Instant createdAt() { return createdAt; }

	boolean due(Instant now) {
		return nextAttemptAt != null && !nextAttemptAt.isAfter(now);
	}

	void finishAttempt(boolean delivered, int attemptNumber, Instant retryAt) {
		if (delivered) {
			deliveryStatus = NotificationDeliveryStatus.DELIVERED;
		} else if (attemptNumber >= 4) {
			deliveryStatus = NotificationDeliveryStatus.UNDELIVERED;
		} else {
			deliveryStatus = NotificationDeliveryStatus.PENDING_RETRY;
		}
		nextAttemptAt = deliveryStatus == NotificationDeliveryStatus.PENDING_RETRY ? retryAt : null;
	}
}
