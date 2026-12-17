package com.paylink.catalog.application;

import com.paylink.catalog.domain.CatalogAuditRecord;
import com.paylink.catalog.domain.CatalogAuditRepository;
import java.util.UUID;

import org.springframework.stereotype.Service;

@Service
public class CatalogAuditService {

	private final CatalogAuditRepository auditRepository;

	public CatalogAuditService(CatalogAuditRepository auditRepository) {
		this.auditRepository = auditRepository;
	}

	public void record(String actor, String action, String resourceType, UUID resourceId) {
		if (actor == null || actor.isBlank()) {
			throw new IllegalArgumentException("actor must not be blank");
		}
		auditRepository.save(new CatalogAuditRecord(
				UUID.randomUUID(),
				actor,
				action,
				resourceType,
				resourceId.toString()));
	}
}
