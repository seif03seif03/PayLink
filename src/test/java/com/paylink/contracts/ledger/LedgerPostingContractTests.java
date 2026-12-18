package com.paylink.contracts.ledger;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;

import java.math.BigDecimal;
import java.util.ArrayList;
import java.util.List;
import java.util.UUID;

import org.junit.jupiter.api.Test;

class LedgerPostingContractTests {
	@Test
	void copiesTheEntriesSoThePostingCommandIsImmutable() {
		List<LedgerEntryPosting> entries = new ArrayList<>();
		entries.add(entry());
		LedgerPostingCommand command = new LedgerPostingCommand(null, null, "operation-1",
				"Top up", entries);

		entries.clear();

		assertEquals(1, command.entries().size());
		assertThrows(UnsupportedOperationException.class, () -> command.entries().clear());
	}

	@Test
	void requiresOperationReasonAndAtLeastOneEntry() {
		assertThrows(IllegalArgumentException.class, () -> new LedgerPostingCommand(null, null,
				" ", "Top up", List.of(entry())));
		assertThrows(IllegalArgumentException.class, () -> new LedgerPostingCommand(null, null,
				"operation-1", " ", List.of(entry())));
		assertThrows(IllegalArgumentException.class, () -> new LedgerPostingCommand(null, null,
				"operation-1", "Top up", List.of()));
	}

	private LedgerEntryPosting entry() {
		return new LedgerEntryPosting(UUID.randomUUID(), null, LedgerBucket.AVAILABLE,
				new BigDecimal("1.00"), LedgerEntryType.TOP_UP);
	}
}
