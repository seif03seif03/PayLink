package com.paylink.contracts.audit;

import java.time.Instant;
import java.util.UUID;

public record AuditRecordCommand(UUID actorAccountId, UUID paymentId, String action,
		String reason, Instant occurredAt, String operationId) {
}
