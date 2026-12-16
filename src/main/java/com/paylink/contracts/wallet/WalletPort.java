package com.paylink.contracts.wallet;

import java.util.UUID;

public interface WalletPort {
	WalletBalance balanceOf(UUID accountId);
	HoldResult hold(HoldFundsCommand command);
	void capture(CaptureFundsCommand command);
	void release(ReleaseFundsCommand command);
}
