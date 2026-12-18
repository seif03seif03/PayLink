package com.paylink.wallet.application;

import java.util.UUID;

public class WalletNotFoundException extends RuntimeException {
	private static final long serialVersionUID = 1L;

	public WalletNotFoundException(UUID accountId) {
		super("Wallet does not exist for account " + accountId);
	}
}
