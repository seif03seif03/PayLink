package com.paylink.payment.infrastructure;

import java.util.Optional;
import java.util.UUID;

import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Lock;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import jakarta.persistence.LockModeType;

public interface QuoteSnapshotRepository extends JpaRepository<QuoteSnapshotEntity, UUID> {
	@Lock(LockModeType.PESSIMISTIC_WRITE)
	@Query("select quote from QuoteSnapshotEntity quote where quote.quoteId = :quoteId")
	Optional<QuoteSnapshotEntity> findByQuoteIdForUpdate(@Param("quoteId") UUID quoteId);
}
