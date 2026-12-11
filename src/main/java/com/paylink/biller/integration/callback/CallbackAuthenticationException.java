package com.paylink.biller.integration.callback;

public class CallbackAuthenticationException extends RuntimeException {

	public CallbackAuthenticationException() {
		super("Callback authentication failed");
	}
}
