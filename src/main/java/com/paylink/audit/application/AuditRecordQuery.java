package com.paylink.audit.application;

import java.time.Instant;
import java.util.UUID;

/** Optional filters for read-only audit review. The end timestamp is exclusive. */
public record AuditRecordQuery(Instant fromInclusive, Instant toExclusive,
		UUID actorAccountId, UUID paymentId) {

	public AuditRecordQuery {
		if (fromInclusive != null && toExclusive != null
				&& !fromInclusive.isBefore(toExclusive)) {
			throw new IllegalArgumentException("fromInclusive must be before toExclusive");
		}
	}
}
