package com.paylink.payment.application;

import java.util.Objects;
import java.util.UUID;

import com.paylink.contracts.common.Money;

/** First-seen quote amount to validate before reserving daily payment capacity. */
public record PaymentLimitCommand(UUID accountId, String paymentAttemptId, Money billAmount) {
	public PaymentLimitCommand {
		Objects.requireNonNull(accountId, "accountId must not be null");
		if (paymentAttemptId == null || paymentAttemptId.isBlank()) {
			throw new IllegalArgumentException("paymentAttemptId must not be blank");
		}
		Objects.requireNonNull(billAmount, "billAmount must not be null");
	}
}
