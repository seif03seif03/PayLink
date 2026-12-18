package com.paylink.contracts.fee;

import java.util.UUID;
import com.paylink.contracts.common.Money;

/** Owned by Fees and Commissions; payment quotes snapshot its returned values. */
public interface FeeCalculator {
	FeeQuote quote(UUID serviceId, Money billAmount);
	Money agentCommission(Money actualFee);
}
