package com.paylink.catalog.application;

import com.paylink.catalog.domain.CatalogAuditRecord;
import com.paylink.catalog.domain.CatalogAuditRepository;
import java.util.UUID;
import java.time.Clock;

import com.paylink.contracts.audit.AuditPort;
import com.paylink.contracts.audit.AuditRecordCommand;

import org.springframework.stereotype.Service;

@Service
public class CatalogAuditService {

	private final CatalogAuditRepository auditRepository;
	private final AuditPort audit;
	private final Clock clock;

	public CatalogAuditService(CatalogAuditRepository auditRepository, AuditPort audit, Clock clock) {
		this.auditRepository = auditRepository;
		this.audit = audit;
		this.clock = clock;
	}

	public void record(String actor, String action, String resourceType, UUID resourceId) {
		if (actor == null || actor.isBlank()) {
			throw new IllegalArgumentException("actor must not be blank");
		}
		UUID operationId = UUID.randomUUID();
		auditRepository.save(new CatalogAuditRecord(
				operationId,
				actor,
				action,
				resourceType,
				resourceId.toString()));
		UUID accountId;
		try {
			accountId = UUID.fromString(actor);
		} catch (IllegalArgumentException nonUuidSubject) {
			// Preserve existing non-UUID JWT subjects until Accounts defines identity mapping.
			accountId = null;
		}
		audit.record(new AuditRecordCommand(accountId, null, action,
				"Catalog " + resourceType + " " + resourceId + "; actor " + actor,
				clock.instant(), "catalog:" + operationId));
	}
}
