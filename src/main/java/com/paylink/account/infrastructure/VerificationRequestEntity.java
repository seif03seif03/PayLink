package com.paylink.account.infrastructure;

import java.time.Instant;
import java.util.UUID;

import com.paylink.account.domain.VerificationRequest;
import com.paylink.account.domain.VerificationRequestStatus;
import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.Id;
import jakarta.persistence.Table;

@Entity
@Table(name = "account_verification_request")
class VerificationRequestEntity {
	@Id
	@Column(name = "request_id", nullable = false, updatable = false)
	private UUID id;

	@Column(name = "account_id", nullable = false, updatable = false)
	private UUID accountId;

	@Column(name = "simulated_id", nullable = false, length = 100, updatable = false)
	private String simulatedId;

	@Enumerated(EnumType.STRING)
	@Column(nullable = false, length = 20)
	private VerificationRequestStatus status;

	@Column(name = "submitted_at", nullable = false, updatable = false)
	private Instant submittedAt;

	@Column(name = "decided_by")
	private UUID decidedBy;

	@Column(name = "decision_reason", length = 1000)
	private String decisionReason;

	@Column(name = "decided_at")
	private Instant decidedAt;

	protected VerificationRequestEntity() {
	}

	private VerificationRequestEntity(VerificationRequest request) {
		id = request.id();
		accountId = request.accountId();
		simulatedId = request.simulatedId();
		status = request.status();
		submittedAt = request.submittedAt();
		decidedBy = request.decidedBy();
		decisionReason = request.decisionReason();
		decidedAt = request.decidedAt();
	}

	static VerificationRequestEntity from(VerificationRequest request) {
		return new VerificationRequestEntity(request);
	}

	VerificationRequest toDomain() {
		return new VerificationRequest(id, accountId, simulatedId, status, submittedAt,
				decidedBy, decisionReason, decidedAt);
	}
}
