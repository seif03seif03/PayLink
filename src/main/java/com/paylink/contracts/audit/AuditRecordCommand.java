package com.paylink.contracts.audit;

import java.time.Instant;
import java.util.UUID;

/** Immutable command for recording an audit event. */
public record AuditRecordCommand(UUID actorAccountId, UUID paymentId, String action,
		String reason, Instant occurredAt, String operationId) {
}
