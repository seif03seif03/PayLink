package com.paylink.account.application;

import java.util.List;
import java.util.Optional;
import java.util.UUID;

import com.paylink.account.domain.VerificationRequest;

public interface AccountVerificationStore {
	VerificationRequest save(VerificationRequest request);

	Optional<VerificationRequest> findById(UUID requestId);

	Optional<VerificationRequest> findPendingByAccountId(UUID accountId);

	List<VerificationRequest> findPending();
}
