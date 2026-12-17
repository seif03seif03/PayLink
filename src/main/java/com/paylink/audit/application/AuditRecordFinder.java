package com.paylink.audit.application;

import java.util.List;

import com.paylink.audit.domain.AuditRecord;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/** Read-only audit lookup for authorized review workflows. */
@Service
public class AuditRecordFinder {

	private final AuditRecordStore store;

	public AuditRecordFinder(AuditRecordStore store) {
		this.store = store;
	}

	@Transactional(readOnly = true)
	public List<AuditRecord> find(AuditRecordQuery query) {
		if (query == null) {
			throw new IllegalArgumentException("query must not be null");
		}
		return store.find(query);
	}
}
