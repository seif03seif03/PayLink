package com.paylink.payment.application;

/** Outcome of the single-payment and daily-limit checks. */
public record PaymentLimitDecision(boolean permitted, String rejectionReason) {
	public static PaymentLimitDecision allow() {
		return new PaymentLimitDecision(true, null);
	}

	public static PaymentLimitDecision deny(String reason) {
		if (reason == null || reason.isBlank()) {
			throw new IllegalArgumentException("reason must not be blank");
		}
		return new PaymentLimitDecision(false, reason);
	}
}
