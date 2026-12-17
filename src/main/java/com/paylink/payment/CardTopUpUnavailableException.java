package com.paylink.payment;

public class CardTopUpUnavailableException extends RuntimeException {

	public CardTopUpUnavailableException() {
		super("Card top-ups are unavailable until a payment provider is integrated");
	}
}
