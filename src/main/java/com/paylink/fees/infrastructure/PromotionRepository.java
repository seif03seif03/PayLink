package com.paylink.fees.infrastructure;

import java.time.Instant;
import java.util.List;
import java.util.Optional;
import java.util.UUID;

import org.springframework.data.jpa.repository.JpaRepository;

import com.paylink.fees.domain.Promotion;

/** Persistence access for biller promotions. */
public interface PromotionRepository extends JpaRepository<Promotion, UUID> {
	Optional<Promotion> findFirstByBillerIdAndActiveTrueAndStartsAtLessThanEqualAndEndsAtAfter(
			UUID billerId, Instant startsAt, Instant endsAt);

	List<Promotion> findAllByBillerIdOrderByStartsAtDesc(UUID billerId);
}
