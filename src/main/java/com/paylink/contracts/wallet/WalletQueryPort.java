package com.paylink.contracts.wallet;

import java.util.UUID;

import com.paylink.contracts.ledger.LedgerEntryPage;

/** Account-scoped Wallet reads; callers never provide an unowned wallet ID. */
public interface WalletQueryPort {
	WalletBalance balanceOf(UUID accountId);

	LedgerEntryPage history(UUID accountId, int page, int size);
}
