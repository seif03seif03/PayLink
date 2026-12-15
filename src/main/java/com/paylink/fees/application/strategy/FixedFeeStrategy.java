package com.paylink.fees.application.strategy;

import java.util.Objects;

import org.springframework.stereotype.Component;

import com.paylink.contracts.common.Money;
import com.paylink.fees.domain.FeeRule;
import com.paylink.fees.domain.FeeRuleType;

/** Calculates the configured fixed fee. */
@Component
public class FixedFeeStrategy implements FeeCalculationStrategy {
	@Override
	public boolean supports(FeeRule rule, boolean promotionApplied) {
		return !promotionApplied && rule.getRuleType() == FeeRuleType.FIXED;
	}

	@Override
	public Money calculate(FeeRule rule, Money billAmount) {
		Objects.requireNonNull(billAmount, "billAmount must not be null");
		return Money.of(Objects.requireNonNull(rule.getFixedAmount(),
				"fixedAmount must be configured"));
	}
}
