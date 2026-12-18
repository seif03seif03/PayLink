package com.paylink.contracts.wallet;

import java.util.UUID;

import com.paylink.contracts.common.Money;

/** Wallet-owned boundary for externally authorized customer top-ups. */
public interface WalletTopUpPort {
	void topUp(UUID accountId, Money amount, String paymentToken, String operationId);
}
