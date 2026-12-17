package com.paylink.fraud.domain;

import java.util.Objects;
import java.util.UUID;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.Id;
import jakarta.persistence.Table;

/** Per-account mutex row used to serialize velocity checks across application instances. */
@Entity
@Table(name = "fraud_account_velocity_lock")
public class FraudAccountVelocityLock {
	@Id
	@Column(name = "account_id", nullable = false, updatable = false)
	private UUID accountId;

	protected FraudAccountVelocityLock() {
	}

	public FraudAccountVelocityLock(UUID accountId) {
		this.accountId = Objects.requireNonNull(accountId, "accountId must not be null");
	}

	public UUID getAccountId() {
		return accountId;
	}
}
