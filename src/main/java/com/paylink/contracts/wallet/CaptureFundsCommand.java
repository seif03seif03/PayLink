package com.paylink.contracts.wallet;

import java.util.UUID;

import com.paylink.contracts.common.Money;

public record CaptureFundsCommand(UUID paymentId, String operationId, Money billAmount,
		Money feeAmount, UUID agentAccountId, Money agentCommission) {
	public CaptureFundsCommand {
		if (agentAccountId == null && agentCommission != null
				&& agentCommission.amount().signum() != 0) {
			throw new IllegalArgumentException("a non-zero commission requires an agent account");
		}
	}
}
