package com.paylink.contracts.ledger;

import java.math.BigDecimal;
import java.time.Instant;
import java.util.UUID;

/** Read-only ledger entry representation returned to other modules. */
public record LedgerEntryView(UUID id, UUID walletId, UUID paymentId, UUID holdId,
		LedgerBucket bucket, BigDecimal signedAmount, LedgerEntryType type,
		Instant createdAt, String operationId, UUID reversalOfEntryId) {
}
