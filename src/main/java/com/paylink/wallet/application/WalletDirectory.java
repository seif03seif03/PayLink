package com.paylink.wallet.application;

import java.util.Optional;
import java.util.UUID;

import com.paylink.wallet.domain.Wallet;

/** Wallet lookup boundary used by the Wallet query service. */
public interface WalletDirectory {
	Optional<Wallet> findByAccountId(UUID accountId);

	Optional<Wallet> findSystemWallet(String walletCode);
}
