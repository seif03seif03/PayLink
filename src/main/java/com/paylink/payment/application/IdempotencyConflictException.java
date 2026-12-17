package com.paylink.payment.application;

/** The client reused an idempotency key for a different payment request. */
public class IdempotencyConflictException extends RuntimeException {
	public IdempotencyConflictException() {
		super("IDEMPOTENCY_KEY_CONFLICT");
	}
}
