package com.paylink.audit.infrastructure;

import java.util.Optional;
import java.util.List;

import com.paylink.audit.application.AuditRecordStore;
import com.paylink.audit.application.AuditRecordQuery;
import com.paylink.audit.domain.AuditRecord;
import org.springframework.stereotype.Repository;

@Repository
class JpaAuditRecordStore implements AuditRecordStore {

	private final AuditRecordRepository repository;

	JpaAuditRecordStore(AuditRecordRepository repository) {
		this.repository = repository;
	}

	@Override
	public Optional<AuditRecord> findByOperationId(String operationId) {
		return repository.findByOperationId(operationId).map(AuditRecordEntity::toDomain);
	}

	@Override
	public void append(AuditRecord record) {
		repository.saveAndFlush(AuditRecordEntity.from(record));
	}

	@Override
	public List<AuditRecord> find(AuditRecordQuery query) {
		return repository.findForReview(query.fromInclusive(), query.toExclusive(),
				query.actorAccountId(), query.paymentId()).stream()
				.map(AuditRecordEntity::toDomain).toList();
	}
}
