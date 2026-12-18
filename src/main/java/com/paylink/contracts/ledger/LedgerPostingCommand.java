package com.paylink.contracts.ledger;

import java.util.List;
import java.util.UUID;

/** One atomic, idempotent group of ledger movements. */
public record LedgerPostingCommand(UUID actorAccountId, UUID paymentId, String operationId,
		String reason, List<LedgerEntryPosting> entries) {
	public LedgerPostingCommand {
		if (operationId == null || operationId.isBlank()) {
			throw new IllegalArgumentException("operationId must not be blank");
		}
		if (operationId.length() > 255) {
			throw new IllegalArgumentException("operationId must not exceed 255 characters");
		}
		if (reason == null || reason.isBlank()) {
			throw new IllegalArgumentException("reason must not be blank");
		}
		if (reason.length() > 1000) {
			throw new IllegalArgumentException("reason must not exceed 1000 characters");
		}
		if (entries == null) {
			throw new NullPointerException("entries must not be null");
		}
		entries = List.copyOf(entries);
		if (entries.isEmpty()) {
			throw new IllegalArgumentException("entries must not be empty");
		}
	}
}
