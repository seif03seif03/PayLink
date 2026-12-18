package com.paylink.fraud.domain;

import java.time.Instant;
import java.util.UUID;

import org.springframework.data.jpa.repository.JpaRepository;

/** Persistence access for first-seen payment attempts. */
public interface PaymentAttemptRepository extends JpaRepository<PaymentAttempt, String> {
	long countByAccountIdAndAttemptedAtAfterAndAttemptedAtLessThanEqual(UUID accountId,
			Instant cutoffExclusive, Instant throughInclusive);
}
