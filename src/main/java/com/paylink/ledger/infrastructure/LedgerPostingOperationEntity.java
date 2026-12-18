package com.paylink.ledger.infrastructure;

import java.time.Instant;
import java.util.UUID;

import jakarta.persistence.Column;
import org.hibernate.annotations.JdbcTypeCode;
import org.hibernate.type.SqlTypes;
import jakarta.persistence.Entity;
import jakarta.persistence.Id;
import jakarta.persistence.Table;
import org.hibernate.annotations.Immutable;

@Entity
@Immutable
@Table(name = "ledger_posting_operation")
class LedgerPostingOperationEntity {
	@Id
	@Column(name = "operation_id", nullable = false, length = 255, updatable = false)
	private String operationId;

	@JdbcTypeCode(SqlTypes.CHAR)
	@Column(nullable = false, length = 64, columnDefinition = "char(64)", updatable = false)
	private String fingerprint;

	@Column(name = "actor_account_id", updatable = false)
	private UUID actorAccountId;

	@Column(name = "payment_id", updatable = false)
	private UUID paymentId;

	@Column(nullable = false, length = 1000, updatable = false)
	private String reason;

	@Column(name = "created_at", nullable = false, updatable = false)
	private Instant createdAt;

	protected LedgerPostingOperationEntity() {
	}

	LedgerPostingOperationEntity(String operationId, String fingerprint, UUID actorAccountId,
			UUID paymentId, String reason, Instant createdAt) {
		this.operationId = operationId;
		this.fingerprint = fingerprint;
		this.actorAccountId = actorAccountId;
		this.paymentId = paymentId;
		this.reason = reason;
		this.createdAt = createdAt;
	}

	String getFingerprint() {
		return fingerprint;
	}
}
