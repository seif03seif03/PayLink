package com.paylink.contracts.ledger;

import java.util.Objects;
import java.util.UUID;

/** Bounded page request for a wallet's newest ledger entries. */
public record LedgerHistoryQuery(UUID walletId, int page, int size) {
	public static final int MAX_PAGE_SIZE = 100;

	public LedgerHistoryQuery {
		Objects.requireNonNull(walletId, "walletId must not be null");
		if (page < 0) {
			throw new IllegalArgumentException("page must not be negative");
		}
		if (size < 1 || size > MAX_PAGE_SIZE) {
			throw new IllegalArgumentException("size must be between 1 and " + MAX_PAGE_SIZE);
		}
	}
}
