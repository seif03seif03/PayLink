package com.paylink.payment.infrastructure;

import java.util.UUID;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.Id;
import jakarta.persistence.Table;

/** Per-account database mutex for payment idempotency decisions. */
@Entity
@Table(name = "payment_idempotency_lock")
public class PaymentIdempotencyLock {
	@Id
	@Column(name = "account_id", nullable = false, updatable = false)
	private UUID accountId;

	protected PaymentIdempotencyLock() {
	}
}
