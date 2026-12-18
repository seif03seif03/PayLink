package com.paylink.payment;

public class ExistingPaymentException extends RuntimeException {

	private final PaymentReceipt receipt;

	public ExistingPaymentException(PaymentReceipt receipt) {
		super("Idempotent payment already exists");
		this.receipt = receipt;
	}

	public PaymentReceipt receipt() {
		return receipt;
	}
}
