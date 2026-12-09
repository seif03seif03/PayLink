package com.paylink.contracts.common;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.util.Objects;

/** Exact EGP amount exchanged across module boundaries. */
public record Money(BigDecimal amount) {
	public Money {
		Objects.requireNonNull(amount, "amount must not be null");
		amount = amount.setScale(2, RoundingMode.HALF_UP);
	}

	public static Money of(BigDecimal amount) {
		return new Money(amount);
	}
}
