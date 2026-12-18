package com.paylink.audit.infrastructure;

import java.time.Instant;
import java.util.UUID;

import com.paylink.audit.domain.AuditRecord;
import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.Table;
import org.hibernate.annotations.Immutable;

@Entity
@Immutable
@Table(name = "audit_record")
class AuditRecordEntity {

	@Id
	@GeneratedValue(strategy = GenerationType.UUID)
	private UUID id;

	@Column(name = "actor_account_id", updatable = false)
	private UUID actorAccountId;

	@Column(name = "payment_id", updatable = false)
	private UUID paymentId;

	@Column(name = "ledger_entry_id", updatable = false)
	private UUID ledgerEntryId;

	@Column(name = "operation_id", nullable = false, unique = true, length = 200,
			updatable = false)
	private String operationId;

	@Column(nullable = false, length = 100, updatable = false)
	private String action;

	@Column(nullable = false, length = 1000, updatable = false)
	private String reason;

	@Column(name = "occurred_at", nullable = false, updatable = false)
	private Instant occurredAt;

	@Column(name = "before_state", length = 4000, updatable = false)
	private String beforeState;

	@Column(name = "after_state", length = 4000, updatable = false)
	private String afterState;

	protected AuditRecordEntity() {
	}

	private AuditRecordEntity(AuditRecord record) {
		actorAccountId = record.actorAccountId();
		paymentId = record.paymentId();
		ledgerEntryId = record.ledgerEntryId();
		operationId = record.operationId();
		action = record.action();
		reason = record.reason();
		occurredAt = record.occurredAt();
		beforeState = record.beforeState();
		afterState = record.afterState();
	}

	static AuditRecordEntity from(AuditRecord record) {
		return new AuditRecordEntity(record);
	}

	AuditRecord toDomain() {
		return new AuditRecord(actorAccountId, paymentId, ledgerEntryId, action, reason,
				occurredAt, operationId, beforeState, afterState);
	}

	UUID getId() {
		return id;
	}

	String getReason() {
		return reason;
	}
}
