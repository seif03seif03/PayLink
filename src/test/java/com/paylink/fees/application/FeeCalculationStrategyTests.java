package com.paylink.fees.application;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.math.BigDecimal;
import java.time.Instant;
import java.util.UUID;

import org.junit.jupiter.api.Test;

import com.paylink.contracts.common.Money;
import com.paylink.fees.domain.FeeRule;
import com.paylink.fees.domain.FeeRuleType;
import com.paylink.fees.application.strategy.FixedFeeStrategy;
import com.paylink.fees.application.strategy.PercentageFeeStrategy;
import com.paylink.fees.application.strategy.PromotionalFeeStrategy;
import com.paylink.fees.application.strategy.TieredFeeStrategy;

class FeeCalculationStrategyTests {
	private static final Instant START = Instant.parse("2026-12-12T00:00:00Z");
	private static final Instant END = Instant.parse("2026-12-13T00:00:00Z");

	@Test
	void fixedStrategySupportsOnlyUnpromotedFixedRules() {
		FixedFeeStrategy strategy = new FixedFeeStrategy();
		FeeRule fixed = rule(FeeRuleType.FIXED, "2.50", null, null, null, null, null);
		FeeRule percentage = rule(FeeRuleType.PERCENTAGE, null, "0.0150", "1.00",
				null, null, null);

		assertTrue(strategy.supports(fixed, false));
		assertFalse(strategy.supports(fixed, true));
		assertFalse(strategy.supports(percentage, false));
		assertEquals(money("2.50"), strategy.calculate(fixed, money("350.00")));
	}

	@Test
	void percentageStrategyAppliesMinimumAndRoundsHalfUp() {
		PercentageFeeStrategy strategy = new PercentageFeeStrategy();
		FeeRule percentage = rule(FeeRuleType.PERCENTAGE, null, "0.0150", "1.00",
				null, null, null);

		assertTrue(strategy.supports(percentage, false));
		assertEquals(money("1.00"), strategy.calculate(percentage, money("50.00")));
		assertEquals(money("3.02"), strategy.calculate(percentage, money("201.00")));
	}

	@Test
	void tieredStrategyUsesTheLowerFeeAtTheThreshold() {
		TieredFeeStrategy strategy = new TieredFeeStrategy();
		FeeRule tiered = rule(FeeRuleType.TIERED, null, null, null, "200.00", "2.00", "4.00");

		assertTrue(strategy.supports(tiered, false));
		assertEquals(money("2.00"), strategy.calculate(tiered, money("200.00")));
		assertEquals(money("4.00"), strategy.calculate(tiered, money("200.01")));
	}

	@Test
	void promotionalStrategyReturnsZeroAndOnlySupportsPromotedQuotes() {
		PromotionalFeeStrategy strategy = new PromotionalFeeStrategy();
		FeeRule fixed = rule(FeeRuleType.FIXED, "2.50", null, null, null, null, null);

		assertTrue(strategy.supports(fixed, true));
		assertFalse(strategy.supports(fixed, false));
		assertEquals(money("0.00"), strategy.calculate(fixed, money("350.00")));
	}

	private FeeRule rule(FeeRuleType type, String fixedAmount, String rate, String minimum,
			String threshold, String lowerTier, String upperTier) {
		return new FeeRule(UUID.randomUUID(), UUID.randomUUID(), type, decimal(fixedAmount),
				decimal(rate), decimal(minimum), decimal(threshold), decimal(lowerTier),
				decimal(upperTier), START, END, true);
	}

	private BigDecimal decimal(String value) {
		return value == null ? null : new BigDecimal(value);
	}

	private Money money(String value) {
		return Money.of(new BigDecimal(value));
	}
}
