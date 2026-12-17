package com.paylink.payment;

public class IdempotencyConflictException extends RuntimeException {

	public IdempotencyConflictException() {
		super("Idempotency key was already used for different payment data");
	}
}
