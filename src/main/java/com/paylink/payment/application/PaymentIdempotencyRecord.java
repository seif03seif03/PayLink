package com.paylink.payment.application;

import java.util.Objects;

/** Stored request fingerprint and the immutable result it produced. */
public record PaymentIdempotencyRecord(String requestFingerprint,
		PaymentInitiationResult result) {
	public PaymentIdempotencyRecord {
		if (requestFingerprint == null || requestFingerprint.isBlank()) {
			throw new IllegalArgumentException("requestFingerprint must not be blank");
		}
		Objects.requireNonNull(result, "result must not be null");
	}
}
