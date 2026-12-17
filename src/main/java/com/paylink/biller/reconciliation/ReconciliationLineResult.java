package com.paylink.biller.reconciliation;

import java.math.BigDecimal;

public record ReconciliationLineResult(
		String paymentReference,
		String billerReference,
		BigDecimal billerAmount,
		SettlementStatus settlementStatus,
		String result,
		String differenceReason) {
}
