package com.paylink.ledger.application;

import java.time.Instant;
import java.util.List;
import java.util.Optional;
import java.util.UUID;

import com.paylink.ledger.domain.LedgerEntry;

/** Persistence boundary for append-only posting operations and entries. */
public interface LedgerPostingStore {
	void lockOperation(String operationId);

	Optional<String> findFingerprint(String operationId);

	Optional<LedgerEntry> findEntryById(UUID entryId);

	boolean hasReversal(UUID sourceEntryId);

	void appendOperation(String operationId, String fingerprint, UUID actorAccountId,
			UUID paymentId, String reason, Instant occurredAt);

	void appendEntries(List<LedgerEntry> entries);
}
