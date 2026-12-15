package com.paylink.fees.application.strategy;

import com.paylink.contracts.common.Money;
import com.paylink.fees.domain.FeeRule;

/** One interchangeable fee calculation algorithm. */
public interface FeeCalculationStrategy {
	boolean supports(FeeRule rule, boolean promotionApplied);

	Money calculate(FeeRule rule, Money billAmount);
}
