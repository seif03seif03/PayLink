package com.paylink.contracts.payment;

import java.time.Instant;
import java.util.UUID;

import com.paylink.contracts.common.Money;

/** Published after commit; consumers must deduplicate by eventId. */
public record PaymentOutcomeEvent(UUID eventId, UUID paymentId, UUID accountId,
		String paymentReference, PaymentStatus status, Money billAmount, Money feeAmount,
		Money totalAmount, String reason, Instant occurredAt) {
}
