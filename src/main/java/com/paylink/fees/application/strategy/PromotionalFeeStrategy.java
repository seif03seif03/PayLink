package com.paylink.fees.application.strategy;

import java.math.BigDecimal;

import org.springframework.stereotype.Component;

import com.paylink.contracts.common.Money;
import com.paylink.fees.domain.FeeRule;

/** Waives the fee when the service's biller has an active promotion. */
@Component
public class PromotionalFeeStrategy implements FeeCalculationStrategy {
	@Override
	public boolean supports(FeeRule rule, boolean promotionApplied) {
		return promotionApplied;
	}

	@Override
	public Money calculate(FeeRule rule, Money billAmount) {
		return Money.of(BigDecimal.ZERO);
	}
}
