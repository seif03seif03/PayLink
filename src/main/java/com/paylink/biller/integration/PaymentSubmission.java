package com.paylink.biller.integration;

import java.math.BigDecimal;
import java.util.Map;
import java.util.Objects;

public record PaymentSubmission(
		String billerCode,
		String paymentReference,
		String billerReference,
		BigDecimal billAmount,
		Map<String, String> customerInputs) {

	public PaymentSubmission {
		billerCode = requireText(billerCode, "billerCode");
		paymentReference = requireText(paymentReference, "paymentReference");
		billerReference = requireText(billerReference, "billerReference");
		Objects.requireNonNull(billAmount, "billAmount must not be null");
		if (billAmount.signum() <= 0 || billAmount.stripTrailingZeros().scale() > 2) {
			throw new IllegalArgumentException("billAmount must be a positive EGP amount");
		}
		billAmount = billAmount.setScale(2);
		customerInputs = Map.copyOf(Objects.requireNonNull(customerInputs, "customerInputs"));
	}

	private static String requireText(String value, String name) {
		if (value == null || value.isBlank()) {
			throw new IllegalArgumentException(name + " must not be blank");
		}
		return value.trim();
	}
}
