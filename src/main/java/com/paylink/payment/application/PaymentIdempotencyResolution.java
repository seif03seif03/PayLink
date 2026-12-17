package com.paylink.payment.application;

/** A locked idempotency lookup outcome: original result, conflict, or newly created result. */
public record PaymentIdempotencyResolution(PaymentInitiationResult result, boolean conflict) {
	public static PaymentIdempotencyResolution result(PaymentInitiationResult result) {
		return new PaymentIdempotencyResolution(result, false);
	}

	public static PaymentIdempotencyResolution keyConflict() {
		return new PaymentIdempotencyResolution(null, true);
	}
}
