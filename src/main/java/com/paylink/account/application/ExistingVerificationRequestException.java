package com.paylink.account.application;

public class ExistingVerificationRequestException extends RuntimeException {
	private static final long serialVersionUID = 1L;

	public ExistingVerificationRequestException() {
		super("A verification request already exists for this account");
	}
}
