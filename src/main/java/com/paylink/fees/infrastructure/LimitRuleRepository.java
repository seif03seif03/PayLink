package com.paylink.fees.infrastructure;

import java.time.Instant;
import java.util.Optional;
import java.util.UUID;

import org.springframework.data.jpa.repository.JpaRepository;

import com.paylink.contracts.account.VerificationLevel;
import com.paylink.fees.domain.LimitRule;

/** Persistence access for payment limits. */
public interface LimitRuleRepository extends JpaRepository<LimitRule, UUID> {
	Optional<LimitRule> findFirstByVerificationLevelAndActiveTrueAndActiveFromLessThanEqualAndActiveUntilAfter(
			VerificationLevel verificationLevel, Instant atStart, Instant atEnd);
}
