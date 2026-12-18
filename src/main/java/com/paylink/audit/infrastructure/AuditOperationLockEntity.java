package com.paylink.audit.infrastructure;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.Id;
import jakarta.persistence.Table;

/** Per-operation row used to serialize audit writes across application instances. */
@Entity
@Table(name = "audit_operation_lock")
class AuditOperationLockEntity {
	@Id
	@Column(name = "operation_id", nullable = false, length = 200)
	private String operationId;

	protected AuditOperationLockEntity() {
	}
}
