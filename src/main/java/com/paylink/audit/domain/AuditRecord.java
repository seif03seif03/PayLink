package com.paylink.audit.domain;

import java.time.Instant;
import java.util.Objects;
import java.util.UUID;

/** Immutable audit data shared by persistence and audit queries. */
public record AuditRecord(UUID actorAccountId, UUID paymentId, UUID ledgerEntryId,
		String action, String reason, Instant occurredAt, String operationId,
		String beforeState, String afterState) {

	public AuditRecord {
		requireText("action", action, 100);
		requireText("reason", reason, 1000);
		Objects.requireNonNull(occurredAt, "occurredAt must not be null");
		requireText("operationId", operationId, 200);
		requireOptionalMaxLength("beforeState", beforeState, 4000);
		requireOptionalMaxLength("afterState", afterState, 4000);
	}

	private static void requireText(String fieldName, String value, int maxLength) {
		if (value == null || value.isBlank()) {
			throw new IllegalArgumentException(fieldName + " must not be blank");
		}
		requireOptionalMaxLength(fieldName, value, maxLength);
	}

	private static void requireOptionalMaxLength(String fieldName, String value, int maxLength) {
		if (value != null && value.length() > maxLength) {
			throw new IllegalArgumentException(fieldName + " must not exceed " + maxLength
					+ " characters");
		}
	}
}
