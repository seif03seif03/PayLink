package com.paylink.contracts.wallet;

import java.util.UUID;

import com.paylink.contracts.common.Money;

/** Wallet-owned transfer used by agents who deposit cash for a customer. */
public interface AgentCashTransferPort {
	void transferAgentCash(UUID agentAccountId, UUID customerAccountId, Money amount, String operationId);
}
