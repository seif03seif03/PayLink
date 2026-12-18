package com.paylink.payment.domain;

import java.util.Objects;
import java.util.UUID;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.Id;
import jakarta.persistence.Table;

/** Per-account mutex for atomic daily capacity checks and reservations. */
@Entity
@Table(name = "daily_payment_limit_lock")
public class DailyPaymentLimitLock {
	@Id
	@Column(name = "account_id", nullable = false, updatable = false)
	private UUID accountId;

	protected DailyPaymentLimitLock() {
	}

	public DailyPaymentLimitLock(UUID accountId) {
		this.accountId = Objects.requireNonNull(accountId, "accountId must not be null");
	}
}
