package com.paylink.contracts.ledger;

import java.util.UUID;

import com.paylink.contracts.common.Money;

/** Read boundary for ledger-derived wallet balances and entry history. */
public interface LedgerQueryPort {
	LedgerBalance balanceOf(UUID walletId);

	Money balanceOfPayment(UUID walletId, UUID paymentId, LedgerBucket bucket);

	LedgerEntryPage history(LedgerHistoryQuery query);
}
