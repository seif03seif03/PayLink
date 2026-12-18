package com.paylink.account.application;

import java.util.UUID;

public class VerificationRequestNotFoundException extends RuntimeException {
	private static final long serialVersionUID = 1L;

	public VerificationRequestNotFoundException(UUID requestId) {
		super("Verification request not found: " + requestId);
	}
}
