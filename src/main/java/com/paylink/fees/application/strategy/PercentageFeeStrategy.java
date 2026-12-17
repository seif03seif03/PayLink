package com.paylink.fees.application.strategy;

import java.math.BigDecimal;
import java.util.Objects;

import org.springframework.stereotype.Component;

import com.paylink.contracts.common.Money;
import com.paylink.fees.domain.FeeRule;
import com.paylink.fees.domain.FeeRuleType;

/** Calculates a percentage fee, applies its minimum, and rounds once. */
@Component
public class PercentageFeeStrategy implements FeeCalculationStrategy {
	@Override
	public boolean supports(FeeRule rule, boolean promotionApplied) {
		return !promotionApplied && rule.getRuleType() == FeeRuleType.PERCENTAGE;
	}

	@Override
	public Money calculate(FeeRule rule, Money billAmount) {
		Objects.requireNonNull(billAmount, "billAmount must not be null");
		BigDecimal percentageRate = Objects.requireNonNull(rule.getPercentageRate(),
				"percentageRate must be configured");
		BigDecimal minimumFee = Objects.requireNonNull(rule.getMinimumFee(),
				"minimumFee must be configured");
		BigDecimal calculated = billAmount.amount().multiply(percentageRate).max(minimumFee);
		return Money.rounded(calculated);
	}
}
