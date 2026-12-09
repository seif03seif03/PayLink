package com.paylink.contracts.payment;

import java.time.Instant;
import java.util.UUID;

import com.paylink.contracts.common.Money;

/** Immutable server-side input to payment initiation. */
public record QuoteSnapshot(UUID quoteId, UUID accountId, UUID agentAccountId, UUID serviceId,
		String billerCode, String serviceCode, String customerInputFingerprint, Money billAmount,
		Money feeAmount, Money totalAmount, String feeRuleReference, Instant createdAt,
		Instant expiresAt) {
}
