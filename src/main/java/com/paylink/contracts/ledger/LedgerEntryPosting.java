package com.paylink.contracts.ledger;

import java.math.BigDecimal;
import java.util.Objects;
import java.util.UUID;

/** One signed amount to append as part of an atomic posting operation. */
public record LedgerEntryPosting(UUID walletId, UUID holdId, LedgerBucket bucket,
		BigDecimal signedAmount, LedgerEntryType type, UUID reversalOfEntryId) {
	public LedgerEntryPosting {
		Objects.requireNonNull(walletId, "walletId must not be null");
		Objects.requireNonNull(bucket, "bucket must not be null");
		Objects.requireNonNull(signedAmount, "signedAmount must not be null");
		Objects.requireNonNull(type, "type must not be null");
	}

	public LedgerEntryPosting(UUID walletId, UUID holdId, LedgerBucket bucket,
			BigDecimal signedAmount, LedgerEntryType type) {
		this(walletId, holdId, bucket, signedAmount, type, null);
	}
}
