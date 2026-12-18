package com.paylink.contracts.ledger;

import java.util.List;
import java.util.Objects;

/** Immutable, deterministically ordered page of ledger history. */
public record LedgerEntryPage(List<LedgerEntryView> entries, int page, int size, long totalEntries) {
	public LedgerEntryPage {
		entries = List.copyOf(entries);
		if (page < 0 || size < 1 || totalEntries < 0) {
			throw new IllegalArgumentException("invalid ledger page metadata");
		}
		entries.forEach(entry -> Objects.requireNonNull(entry, "entry must not be null"));
	}

	public boolean hasNext() {
		return ((long) page + 1) * size < totalEntries;
	}
}
