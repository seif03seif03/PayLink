package com.paylink.account.application;

public class DuplicateAccountPhoneException extends RuntimeException {
	private static final long serialVersionUID = 1L;

	public DuplicateAccountPhoneException() {
		super("An account with this phone number already exists");
	}
}
