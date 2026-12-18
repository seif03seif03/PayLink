package com.paylink.account.domain;

import java.time.Instant;
import java.util.Objects;
import java.util.UUID;

/** Simulated identity evidence and its admin decision. Diagnostic output redacts the submitted ID. */
public record VerificationRequest(UUID id, UUID accountId, String simulatedId,
		VerificationRequestStatus status, Instant submittedAt, UUID decidedBy,
		String decisionReason, Instant decidedAt) {
	public VerificationRequest {
		Objects.requireNonNull(id, "id must not be null");
		Objects.requireNonNull(accountId, "accountId must not be null");
		if (simulatedId == null || simulatedId.isBlank() || simulatedId.length() > 100) {
			throw new IllegalArgumentException("simulatedId must be nonblank and at most 100 characters");
		}
		Objects.requireNonNull(status, "status must not be null");
		Objects.requireNonNull(submittedAt, "submittedAt must not be null");
		if (status == VerificationRequestStatus.PENDING) {
			if (decidedBy != null || decisionReason != null || decidedAt != null) {
				throw new IllegalArgumentException("pending requests must not have decision data");
			}
		} else {
			Objects.requireNonNull(decidedBy, "decidedBy must not be null");
			if (decisionReason == null || decisionReason.isBlank() || decisionReason.length() > 1000) {
				throw new IllegalArgumentException("decisionReason must be nonblank and at most 1000 characters");
			}
			Objects.requireNonNull(decidedAt, "decidedAt must not be null");
		}
	}

	public static VerificationRequest submit(UUID id, UUID accountId, String simulatedId,
			Instant submittedAt) {
		return new VerificationRequest(id, accountId, simulatedId, VerificationRequestStatus.PENDING,
				submittedAt, null, null, null);
	}

	public VerificationRequest decide(VerificationRequestStatus decision, UUID adminId,
			String reason, Instant decidedAt) {
		if (status != VerificationRequestStatus.PENDING
				|| decision == VerificationRequestStatus.PENDING) {
			throw new IllegalStateException("verification request is not pending");
		}
		return new VerificationRequest(id, accountId, simulatedId, decision, submittedAt,
				adminId, reason, decidedAt);
	}

	@Override
	public String toString() {
		return "VerificationRequest[id=" + id + ", accountId=" + accountId + ", status=" + status
				+ ", submittedAt=" + submittedAt + "]";
	}
}
