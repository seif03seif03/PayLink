package com.paylink.fraud.domain;

import java.util.UUID;

/** Database-specific insert-if-absent operation for the per-account lock row. */
public interface FraudAccountVelocityLockStore {
	int createIfAbsent(UUID accountId);
}
