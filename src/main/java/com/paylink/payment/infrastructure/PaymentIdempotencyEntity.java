package com.paylink.payment.infrastructure;

import java.time.Instant;
import java.util.UUID;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.Id;
import jakarta.persistence.Table;
import jakarta.persistence.UniqueConstraint;

import com.paylink.contracts.payment.PaymentStatus;
import com.paylink.payment.application.PaymentIdempotencyRecord;
import com.paylink.payment.application.PaymentInitiationResult;

/** JPA storage for one account-scoped idempotency key and its original result. */
@Entity
@Table(name = "payment_idempotency", uniqueConstraints = @UniqueConstraint(columnNames = {
		"account_id", "idempotency_key" }))
public class PaymentIdempotencyEntity {
	@Id
	@Column(name = "idempotency_id", nullable = false, updatable = false)
	private UUID idempotencyId;

	@Column(name = "account_id", nullable = false, updatable = false)
	private UUID accountId;

	@Column(name = "idempotency_key", nullable = false, length = 255, updatable = false)
	private String idempotencyKey;

	@Column(name = "request_fingerprint", nullable = false, length = 64, updatable = false)
	private String requestFingerprint;

	@Column(name = "payment_id", nullable = false, unique = true, updatable = false)
	private UUID paymentId;

	@Column(name = "payment_reference", nullable = false, unique = true, length = 100,
			updatable = false)
	private String paymentReference;

	@Enumerated(EnumType.STRING)
	@Column(name = "payment_status", nullable = false, length = 20, updatable = false)
	private PaymentStatus paymentStatus;

	@Column(name = "rejection_reason", length = 100, updatable = false)
	private String rejectionReason;

	@Column(name = "created_at", nullable = false, updatable = false)
	private Instant createdAt;

	protected PaymentIdempotencyEntity() {
	}

	PaymentIdempotencyEntity(UUID accountId, String idempotencyKey, String requestFingerprint,
			PaymentInitiationResult result, Instant createdAt) {
		idempotencyId = UUID.randomUUID();
		this.accountId = accountId;
		this.idempotencyKey = idempotencyKey;
		this.requestFingerprint = requestFingerprint;
		paymentId = result.paymentId();
		paymentReference = result.paymentReference();
		paymentStatus = result.status();
		rejectionReason = result.rejectionReason();
		this.createdAt = createdAt;
	}

	PaymentIdempotencyRecord toRecord() {
		return new PaymentIdempotencyRecord(requestFingerprint, new PaymentInitiationResult(paymentId,
				paymentReference, paymentStatus, rejectionReason));
	}
}
