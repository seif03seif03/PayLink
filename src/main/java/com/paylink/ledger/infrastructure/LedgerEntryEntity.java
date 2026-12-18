package com.paylink.ledger.infrastructure;

import java.math.BigDecimal;
import java.time.Instant;
import java.util.UUID;

import com.paylink.contracts.ledger.LedgerBucket;
import com.paylink.contracts.ledger.LedgerEntryType;
import com.paylink.ledger.domain.LedgerEntry;
import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.Id;
import jakarta.persistence.Table;
import jakarta.persistence.UniqueConstraint;
import org.hibernate.annotations.Immutable;
import org.hibernate.annotations.JdbcTypeCode;
import org.hibernate.type.SqlTypes;

@Entity
@Immutable
@Table(name = "ledger_entry", uniqueConstraints = {
		@UniqueConstraint(name = "uk_ledger_entry_operation",
				columnNames = {"operation_id", "wallet_id", "bucket", "entry_type"}),
		@UniqueConstraint(name = "uk_ledger_entry_reversal_source",
				columnNames = "reversal_of_entry_id")})
class LedgerEntryEntity {

	@Id
	@Column(name = "ledger_entry_id", nullable = false, updatable = false)
	private UUID id;

	@Column(name = "wallet_id", nullable = false, updatable = false)
	private UUID walletId;

	@Column(name = "payment_id", updatable = false)
	private UUID paymentId;

	@Column(name = "hold_id", updatable = false)
	private UUID holdId;

	@Column(name = "reversal_of_entry_id", updatable = false)
	private UUID reversalOfEntryId;

	@Enumerated(EnumType.STRING)
	@Column(nullable = false, length = 20, updatable = false)
	private LedgerBucket bucket;

	@Enumerated(EnumType.STRING)
	@Column(name = "entry_type", nullable = false, length = 40, updatable = false)
	private LedgerEntryType type;

	@Column(name = "signed_amount", nullable = false, precision = 12, scale = 2, updatable = false)
	private BigDecimal signedAmount;

	@JdbcTypeCode(SqlTypes.CHAR)
	@Column(nullable = false, length = 3, columnDefinition = "char(3)", updatable = false)
	private String currency;

	@Column(name = "created_at", nullable = false, updatable = false)
	private Instant createdAt;

	@Column(name = "operation_id", nullable = false, length = 255, updatable = false)
	private String operationId;

	protected LedgerEntryEntity() {
	}

	private LedgerEntryEntity(LedgerEntry entry) {
		id = entry.id();
		walletId = entry.walletId();
		paymentId = entry.paymentId();
		holdId = entry.holdId();
		reversalOfEntryId = entry.reversalOfEntryId();
		bucket = entry.bucket();
		type = entry.type();
		signedAmount = entry.signedAmount();
		currency = entry.currency();
		createdAt = entry.createdAt();
		operationId = entry.operationId();
	}

	static LedgerEntryEntity from(LedgerEntry entry) {
		return new LedgerEntryEntity(entry);
	}

	LedgerEntry toDomain() {
		return new LedgerEntry(id, walletId, paymentId, holdId, bucket, signedAmount, type,
				createdAt, operationId, reversalOfEntryId);
	}

	UUID getId() {
		return id;
	}

	BigDecimal getSignedAmount() {
		return signedAmount;
	}

	String getOperationId() {
		return operationId;
	}
}
