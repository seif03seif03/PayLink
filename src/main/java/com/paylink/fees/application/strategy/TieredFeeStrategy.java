package com.paylink.fees.application.strategy;

import java.math.BigDecimal;
import java.util.Objects;

import org.springframework.stereotype.Component;

import com.paylink.contracts.common.Money;
import com.paylink.fees.domain.FeeRule;
import com.paylink.fees.domain.FeeRuleType;

/** Selects the configured fee according to the bill amount threshold. */
@Component
public class TieredFeeStrategy implements FeeCalculationStrategy {
	@Override
	public boolean supports(FeeRule rule, boolean promotionApplied) {
		return !promotionApplied && rule.getRuleType() == FeeRuleType.TIERED;
	}

	@Override
	public Money calculate(FeeRule rule, Money billAmount) {
		Objects.requireNonNull(billAmount, "billAmount must not be null");
		BigDecimal threshold = Objects.requireNonNull(rule.getThresholdAmount(),
				"thresholdAmount must be configured");
		BigDecimal tierFee = billAmount.amount().compareTo(threshold) <= 0
				? rule.getLowerTierFee() : rule.getUpperTierFee();
		return Money.of(Objects.requireNonNull(tierFee, "tier fee must be configured"));
	}
}
