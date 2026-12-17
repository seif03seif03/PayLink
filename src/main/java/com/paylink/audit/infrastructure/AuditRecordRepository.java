package com.paylink.audit.infrastructure;

import java.util.Optional;
import java.util.UUID;

import org.springframework.data.repository.Repository;

interface AuditRecordRepository extends Repository<AuditRecordEntity, UUID> {

	AuditRecordEntity save(AuditRecordEntity entity);

	AuditRecordEntity saveAndFlush(AuditRecordEntity entity);

	Optional<AuditRecordEntity> findById(UUID id);

	Optional<AuditRecordEntity> findByOperationId(String operationId);

}
