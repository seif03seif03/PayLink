package com.paylink.account.infrastructure;

import java.util.List;
import java.util.Optional;
import java.util.UUID;

import com.paylink.account.application.AccountVerificationStore;
import com.paylink.account.domain.VerificationRequest;
import com.paylink.account.domain.VerificationRequestStatus;
import org.springframework.stereotype.Repository;

@Repository
class JpaAccountVerificationStore implements AccountVerificationStore {
	private final VerificationRequestRepository repository;

	JpaAccountVerificationStore(VerificationRequestRepository repository) {
		this.repository = repository;
	}

	@Override
	public VerificationRequest save(VerificationRequest request) {
		return repository.saveAndFlush(VerificationRequestEntity.from(request)).toDomain();
	}

	@Override
	public Optional<VerificationRequest> findById(UUID requestId) {
		return repository.findById(requestId).map(VerificationRequestEntity::toDomain);
	}

	@Override
	public Optional<VerificationRequest> findPendingByAccountId(UUID accountId) {
		return repository.findFirstByAccountIdAndStatusOrderBySubmittedAtDesc(accountId,
				VerificationRequestStatus.PENDING).map(VerificationRequestEntity::toDomain);
	}

	@Override
	public List<VerificationRequest> findPending() {
		return repository.findByStatusOrderBySubmittedAtAsc(VerificationRequestStatus.PENDING)
				.stream().map(VerificationRequestEntity::toDomain).toList();
	}
}
