package com.paylink.biller.integration;

import java.math.BigDecimal;

public record InquiryResult(
		String billerReference,
		String customerName,
		BigDecimal billAmount,
		String currency,
		String providerMessage) {

	public InquiryResult {
		if (billAmount == null || billAmount.signum() < 0
				|| billAmount.stripTrailingZeros().scale() > 2) {
			throw new IllegalArgumentException("billAmount must be a non-negative EGP amount");
		}
		billAmount = billAmount.setScale(2);
		currency = currency == null ? "EGP" : currency;
		if (!"EGP".equals(currency)) {
			throw new IllegalArgumentException("Only EGP inquiry results are supported");
		}
	}
}
