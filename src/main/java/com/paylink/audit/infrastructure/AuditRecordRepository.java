package com.paylink.audit.infrastructure;

import java.util.Optional;
import java.time.Instant;
import java.util.List;
import java.util.UUID;

import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;
import org.springframework.data.repository.Repository;

interface AuditRecordRepository extends Repository<AuditRecordEntity, UUID> {

	AuditRecordEntity save(AuditRecordEntity entity);

	AuditRecordEntity saveAndFlush(AuditRecordEntity entity);

	Optional<AuditRecordEntity> findById(UUID id);

	Optional<AuditRecordEntity> findByOperationId(String operationId);

	@Query("select record from AuditRecordEntity record "
			+ "where (:fromInclusive is null or record.occurredAt >= :fromInclusive) "
			+ "and (:toExclusive is null or record.occurredAt < :toExclusive) "
			+ "and (:actorAccountId is null or record.actorAccountId = :actorAccountId) "
			+ "and (:paymentId is null or record.paymentId = :paymentId) "
			+ "order by record.occurredAt asc, record.operationId asc")
	List<AuditRecordEntity> findForReview(@Param("fromInclusive") Instant fromInclusive,
			@Param("toExclusive") Instant toExclusive,
			@Param("actorAccountId") UUID actorAccountId,
			@Param("paymentId") UUID paymentId);
}
