package com.paylink.catalog.domain;

import java.time.Instant;
import java.util.UUID;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.PrePersist;
import jakarta.persistence.Table;

@Entity
@Table(name = "catalog_audit_record")
public class CatalogAuditRecord {

	@Id
	@GeneratedValue(strategy = GenerationType.UUID)
	private UUID id;

	@Column(name = "operation_id", nullable = false, unique = true)
	private UUID operationId;

	@Column(nullable = false, length = 255)
	private String actor;

	@Column(nullable = false, length = 100)
	private String action;

	@Column(name = "resource_type", nullable = false, length = 100)
	private String resourceType;

	@Column(name = "resource_id", nullable = false, length = 100)
	private String resourceId;

	@Column(name = "occurred_at", nullable = false)
	private Instant occurredAt;

	protected CatalogAuditRecord() {
	}

	public CatalogAuditRecord(
			UUID operationId,
			String actor,
			String action,
			String resourceType,
			String resourceId) {
		this.operationId = operationId;
		this.actor = actor;
		this.action = action;
		this.resourceType = resourceType;
		this.resourceId = resourceId;
	}

	@PrePersist
	void setOccurredAt() {
		if (occurredAt == null) {
			occurredAt = Instant.now();
		}
	}
}
