package com.paylink.contracts.fee;

import com.paylink.contracts.common.Money;

public record FeeQuote(Money fee, Money total, String appliedRuleReference,
		boolean promotionApplied) {
}
