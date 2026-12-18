package com.paylink.wallet.domain;

import java.time.Instant;
import java.util.Objects;
import java.util.UUID;

/** Wallet identity and ownership; financial balances live only in Ledger. */
public record Wallet(UUID id, UUID ownerAccountId, WalletType type, String currency,
		Instant createdAt, String walletCode) {
	public Wallet {
		Objects.requireNonNull(id, "id must not be null");
		Objects.requireNonNull(type, "type must not be null");
		Objects.requireNonNull(currency, "currency must not be null");
		Objects.requireNonNull(createdAt, "createdAt must not be null");
		if (!"EGP".equals(currency)) {
			throw new IllegalArgumentException("currency must be EGP");
		}
		if ((type == WalletType.SYSTEM) != (ownerAccountId == null)
				|| (type == WalletType.SYSTEM) != (walletCode != null && !walletCode.isBlank())) {
			throw new IllegalArgumentException("system wallets require a code and no account owner");
		}
	}

	public Wallet(UUID id, UUID ownerAccountId, WalletType type, String currency, Instant createdAt) {
		this(id, ownerAccountId, type, currency, createdAt, null);
	}
}
