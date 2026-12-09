package com.paylink.contracts.common;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;

import java.math.BigDecimal;

import org.junit.jupiter.api.Test;

class MoneyTests {

	@Test
	void rejectsAnInputWithMoreThanTwoFractionDigits() {
		assertThrows(IllegalArgumentException.class, () -> Money.of(new BigDecimal("1.234")));
	}

	@Test
	void roundsCalculatedAmountsHalfUpAtTheExplicitCalculationBoundary() {
		assertEquals(new BigDecimal("1.24"), Money.rounded(new BigDecimal("1.235")).amount());
	}
}
