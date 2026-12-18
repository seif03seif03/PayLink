package com.paylink.ledger.infrastructure;

import java.util.Optional;

import org.springframework.data.jpa.repository.JpaRepository;

interface LedgerPostingOperationRepository
		extends JpaRepository<LedgerPostingOperationEntity, String> {
	Optional<LedgerPostingOperationEntity> findByOperationId(String operationId);
}
