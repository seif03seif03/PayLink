package com.paylink.fraud.application;

/** Result of the initial account-status gate for a persisted payment attempt. */
public record PaymentAttemptDecision(String paymentAttemptId, boolean permitted,
		String rejectionReason) {
}
