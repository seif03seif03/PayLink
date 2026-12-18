package com.paylink.ledger.infrastructure;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.Id;
import jakarta.persistence.Table;

@Entity
@Table(name = "ledger_posting_lock")
class LedgerPostingLockEntity {
	@Id
	@Column(name = "operation_id", nullable = false, length = 255)
	private String operationId;

	protected LedgerPostingLockEntity() {
	}
}
