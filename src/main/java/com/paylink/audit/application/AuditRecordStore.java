package com.paylink.audit.application;

import java.util.Optional;
import java.util.List;

import com.paylink.audit.domain.AuditRecord;

/** Persistence boundary for the Audit application service. */
public interface AuditRecordStore {
	void lockOperation(String operationId);

	Optional<AuditRecord> findByOperationId(String operationId);

	void append(AuditRecord record);

	List<AuditRecord> find(AuditRecordQuery query);
}
