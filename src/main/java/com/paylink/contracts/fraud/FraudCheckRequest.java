package com.paylink.contracts.fraud;

import java.util.UUID;

import com.paylink.contracts.common.Money;

/** A first-seen request; rejected attempts are included in the velocity window. */
public record FraudCheckRequest(UUID accountId, UUID paymentId, Money totalAmount,
		String paymentAttemptId, boolean idempotencyConflict) {
	public FraudCheckRequest(UUID accountId, UUID paymentId, Money totalAmount, String paymentAttemptId) {
		this(accountId, paymentId, totalAmount, paymentAttemptId, false);
	}
}
