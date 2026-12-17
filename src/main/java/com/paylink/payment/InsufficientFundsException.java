package com.paylink.payment;

public class InsufficientFundsException extends RuntimeException {

	public InsufficientFundsException() {
		super("Insufficient available wallet funds");
	}
}
