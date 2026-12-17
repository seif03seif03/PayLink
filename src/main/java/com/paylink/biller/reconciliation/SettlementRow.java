package com.paylink.biller.reconciliation;

import java.math.BigDecimal;

public record SettlementRow(
		String paymentReference,
		String billerReference,
		BigDecimal billAmount,
		SettlementStatus status) {

	public SettlementRow {
		if (paymentReference == null || paymentReference.isBlank()) {
			throw new MalformedSettlementFileException("payment_reference is required");
		}
		if (billerReference == null || billerReference.isBlank()) {
			throw new MalformedSettlementFileException("biller_reference is required");
		}
		if (billAmount == null || billAmount.signum() <= 0
				|| billAmount.stripTrailingZeros().scale() > 2) {
			throw new MalformedSettlementFileException("amount must be positive with at most two decimals");
		}
		billAmount = billAmount.setScale(2);
		if (status == null) {
			throw new MalformedSettlementFileException("status is required");
		}
	}
}
