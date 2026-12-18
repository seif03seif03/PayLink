package com.paylink.account.application;

public class InvalidVerificationRequestException extends RuntimeException {
	private static final long serialVersionUID = 1L;

	public InvalidVerificationRequestException(String message) {
		super(message);
	}
}
