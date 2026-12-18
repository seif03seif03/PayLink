package com.paylink.contracts.ledger;

import java.util.Objects;
import java.util.UUID;

import com.paylink.contracts.common.Money;

/** Ledger-derived balance for one wallet. */
public record LedgerBalance(UUID walletId, Money available, Money held) {
	public LedgerBalance {
		Objects.requireNonNull(walletId, "walletId must not be null");
		Objects.requireNonNull(available, "available must not be null");
		Objects.requireNonNull(held, "held must not be null");
	}
}
