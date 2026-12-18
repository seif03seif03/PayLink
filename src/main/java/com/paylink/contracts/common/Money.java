package com.paylink.contracts.common;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.util.Objects;

/** Exact EGP amount exchanged across module boundaries. */
public record Money(BigDecimal amount) {
	public Money {
		requireNonNegative(amount);
		if (amount.stripTrailingZeros().scale() > 2) {
			throw new IllegalArgumentException("EGP amounts support at most two decimal places");
		}
		amount = amount.setScale(2);
	}

	public static Money of(BigDecimal amount) {
		return new Money(amount);
	}

	/** Rounds a calculated amount; API inputs must use {@link #of(BigDecimal)} instead. */
	public static Money rounded(BigDecimal amount) {
		requireNonNegative(amount);
		return new Money(amount.setScale(2, RoundingMode.HALF_UP));
	}

	private static void requireNonNegative(BigDecimal amount) {
		Objects.requireNonNull(amount, "amount must not be null");
		if (amount.signum() < 0) {
			throw new IllegalArgumentException("EGP amounts must not be negative");
		}
	}
}
