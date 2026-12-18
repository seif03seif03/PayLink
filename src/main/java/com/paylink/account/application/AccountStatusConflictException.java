package com.paylink.account.application;

public class AccountStatusConflictException extends RuntimeException {
	private static final long serialVersionUID = 1L;

	public AccountStatusConflictException(String message) {
		super(message);
	}
}
