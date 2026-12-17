package com.paylink.contracts.wallet;

import java.util.UUID;

/** Owned by Wallet and Ledger. All commands are idempotent by operationId. */
public interface WalletPort {
	WalletBalance balanceOf(UUID accountId);
	HoldResult hold(HoldFundsCommand command);
	void capture(CaptureFundsCommand command);
	void release(ReleaseFundsCommand command);
}
