package com.paylink.wallet;

public class InsufficientAgentFundsException extends RuntimeException {

	public InsufficientAgentFundsException() {
		super("Agent wallet has insufficient available funds");
	}
}
