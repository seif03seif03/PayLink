package com.paylink.contracts.fee;

import java.util.Objects;

import com.paylink.contracts.common.Money;

/** Immutable verification-tier payment limits read from effective fee configuration. */
public record PaymentLimitRule(Money dailyLimit, Money minimumPayment, Money maximumPayment) {
	public PaymentLimitRule {
		Objects.requireNonNull(dailyLimit, "dailyLimit must not be null");
		Objects.requireNonNull(minimumPayment, "minimumPayment must not be null");
		Objects.requireNonNull(maximumPayment, "maximumPayment must not be null");
		if (dailyLimit.amount().signum() <= 0 || minimumPayment.amount().signum() < 0
				|| maximumPayment.amount().compareTo(minimumPayment.amount()) < 0) {
			throw new IllegalArgumentException("payment limit values are invalid");
		}
	}
}
