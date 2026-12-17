package com.paylink.biller.integration.callback;

public class PaymentResolutionUnavailableException extends RuntimeException {

	public PaymentResolutionUnavailableException() {
		super("Payment resolution is not available");
	}
}
