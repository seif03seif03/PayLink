package com.paylink.ledger.domain;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;

import java.math.BigDecimal;
import java.time.Instant;
import java.util.UUID;

import com.paylink.contracts.ledger.LedgerBucket;
import com.paylink.contracts.ledger.LedgerEntryType;
import org.junit.jupiter.api.Test;

class LedgerEntryTests {
	private static final UUID ENTRY_ID = UUID.randomUUID();
	private static final UUID WALLET_ID = UUID.randomUUID();
	private static final Instant CREATED_AT = Instant.parse("2026-12-18T12:00:00Z");

	@Test
	void acceptsPositiveAndNegativeExactEgpAmounts() {
		var credit = entry(new BigDecimal("500.00"));
		var debit = entry(new BigDecimal("-12.34"));

		assertEquals(new BigDecimal("500.00"), credit.signedAmount());
		assertEquals(new BigDecimal("-12.34"), debit.signedAmount());
		assertEquals("EGP", credit.currency());
	}

	@Test
	void normalizesWholePiasterAmountsWithoutFloatingPointRounding() {
		assertEquals(new BigDecimal("1.20"), entry(new BigDecimal("1.2")).signedAmount());
	}

	@Test
	void rejectsZeroAndAmountsWithSubPiasterPrecision() {
		assertThrows(IllegalArgumentException.class, () -> entry(BigDecimal.ZERO));
		assertThrows(IllegalArgumentException.class, () -> entry(new BigDecimal("1.001")));
		assertThrows(IllegalArgumentException.class,
				() -> entry(new BigDecimal("10000000000.00")));
	}

	@Test
	void requiresWalletBucketTypeTimestampAndOperationReference() {
		assertThrows(NullPointerException.class, () -> new LedgerEntry(ENTRY_ID, null, null, null,
				LedgerBucket.AVAILABLE, new BigDecimal("1.00"), LedgerEntryType.TOP_UP,
				CREATED_AT, "top-up-1"));
		assertThrows(IllegalArgumentException.class, () -> new LedgerEntry(ENTRY_ID, WALLET_ID,
				null, null, LedgerBucket.AVAILABLE, new BigDecimal("1.00"),
				LedgerEntryType.TOP_UP, CREATED_AT, " "));
	}

	@Test
	void reversalEntriesRequireAnExplicitSourceReference() {
		assertThrows(IllegalArgumentException.class, () -> new LedgerEntry(ENTRY_ID, WALLET_ID,
				null, null, LedgerBucket.AVAILABLE, new BigDecimal("-1.00"),
				LedgerEntryType.REVERSAL, CREATED_AT, "reversal-1"));
	}

	private LedgerEntry entry(BigDecimal amount) {
		return new LedgerEntry(ENTRY_ID, WALLET_ID, null, null, LedgerBucket.AVAILABLE,
				amount, LedgerEntryType.TOP_UP, CREATED_AT, "top-up-1");
	}
}
