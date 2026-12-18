package com.paylink.contracts.ledger;

import static org.junit.jupiter.api.Assertions.assertThrows;

import java.util.UUID;

import org.junit.jupiter.api.Test;

class LedgerHistoryQueryTests {
	@Test
	void requiresNonnegativePageAndBoundedPageSize() {
		UUID walletId = UUID.randomUUID();
		assertThrows(IllegalArgumentException.class, () -> new LedgerHistoryQuery(walletId, -1, 10));
		assertThrows(IllegalArgumentException.class, () -> new LedgerHistoryQuery(walletId, 0, 0));
		assertThrows(IllegalArgumentException.class, () -> new LedgerHistoryQuery(walletId, 0, 101));
	}
}
