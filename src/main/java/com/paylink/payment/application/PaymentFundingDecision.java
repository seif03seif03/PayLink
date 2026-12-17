package com.paylink.payment.application;

/** Result of attempting the initial wallet hold for a payment. */
public record PaymentFundingDecision(boolean held, String rejectionReason) {
	public static PaymentFundingDecision approved() {
		return new PaymentFundingDecision(true, null);
	}

	public static PaymentFundingDecision rejected(String reason) {
		if (reason == null || reason.isBlank()) {
			throw new IllegalArgumentException("reason must not be blank");
		}
		return new PaymentFundingDecision(false, reason);
	}
}
