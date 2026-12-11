package com.paylink.biller.integration.callback;

public class CallbackReplayException extends RuntimeException {

	public CallbackReplayException() {
		super("Callback timestamp is outside the permitted window");
	}
}
