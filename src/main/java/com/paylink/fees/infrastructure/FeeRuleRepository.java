package com.paylink.fees.infrastructure;

import java.time.Instant;
import java.util.List;
import java.util.Optional;
import java.util.UUID;

import org.springframework.data.jpa.repository.JpaRepository;

import com.paylink.fees.domain.FeeRule;

/** Persistence access for fee configuration. */
public interface FeeRuleRepository extends JpaRepository<FeeRule, UUID> {
	Optional<FeeRule> findFirstByServiceIdAndActiveTrueAndActiveFromLessThanEqualAndActiveUntilAfter(
			UUID serviceId, Instant atStart, Instant atEnd);

	List<FeeRule> findAllByServiceIdOrderByActiveFromDesc(UUID serviceId);
}
