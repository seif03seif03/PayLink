package com.paylink.notification.infrastructure;

import java.util.UUID;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.Id;
import jakarta.persistence.Table;

import com.paylink.contracts.notification.NotificationChannel;
import com.paylink.contracts.payment.PaymentStatus;

/** Configurable template selected by terminal payment outcome and channel. */
@Entity
@Table(name = "notification_template")
public class NotificationTemplateEntity {
	@Id
	@Column(name = "template_id", nullable = false, updatable = false)
	private UUID templateId;

	@Column(name = "template_code", nullable = false, unique = true, length = 100)
	private String templateCode;

	@Enumerated(EnumType.STRING)
	@Column(name = "channel", nullable = false, length = 10)
	private NotificationChannel channel;

	@Enumerated(EnumType.STRING)
	@Column(name = "payment_status", nullable = false, length = 20)
	private PaymentStatus paymentStatus;

	@Column(name = "body_template", nullable = false, length = 2000)
	private String bodyTemplate;

	@Column(name = "active", nullable = false)
	private boolean active;

	protected NotificationTemplateEntity() {
	}

	String templateCode() { return templateCode; }
	String bodyTemplate() { return bodyTemplate; }
}
