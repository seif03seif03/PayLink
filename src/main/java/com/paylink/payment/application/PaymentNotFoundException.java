package com.paylink.payment.application;

public class PaymentNotFoundException extends RuntimeException {
	public PaymentNotFoundException() {
		super("Payment not found");
	}
}
