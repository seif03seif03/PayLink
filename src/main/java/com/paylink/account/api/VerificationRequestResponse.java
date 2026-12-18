package com.paylink.account.api;

import java.time.Instant;
import java.util.UUID;

import com.paylink.account.domain.VerificationRequest;
import com.paylink.account.domain.VerificationRequestStatus;

public record VerificationRequestResponse(UUID requestId, UUID accountId,
		VerificationRequestStatus status, Instant submittedAt, UUID decidedBy,
		String decisionReason, Instant decidedAt) {
	public static VerificationRequestResponse from(VerificationRequest request) {
		return new VerificationRequestResponse(request.id(), request.accountId(), request.status(),
				request.submittedAt(), request.decidedBy(), request.decisionReason(), request.decidedAt());
	}
}
