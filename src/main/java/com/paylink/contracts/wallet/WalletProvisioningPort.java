package com.paylink.contracts.wallet;

import java.util.UUID;

/** Wallet-owned operation for creating an account's empty wallet. */
public interface WalletProvisioningPort {
	void openWallet(UUID accountId);
}
