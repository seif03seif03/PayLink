package com.paylink.wallet;

public class CardAuthorizationDeclinedException extends RuntimeException {
	public CardAuthorizationDeclinedException() {
		super("Card authorization was declined");
	}
}
