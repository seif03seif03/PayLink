package com.paylink.contracts.wallet;

import java.util.UUID;
import java.util.Objects;

import com.paylink.contracts.common.Money;

/**
 * Captures a previously-held quote total and directs the Wallet module to create its own
 * immutable bill, fee-income, and optional agent-commission ledger entries.
 */
public record CaptureFundsCommand(UUID paymentId, String operationId, Money billAmount,
		Money feeAmount, UUID agentAccountId, Money agentCommission) {
	public CaptureFundsCommand {
		Objects.requireNonNull(paymentId, "paymentId must not be null");
		HoldFundsCommand.requireOperationId(operationId);
		Objects.requireNonNull(billAmount, "billAmount must not be null");
		Objects.requireNonNull(feeAmount, "feeAmount must not be null");
		Objects.requireNonNull(agentCommission, "agentCommission must not be null");
		if (billAmount.amount().signum() == 0) {
			throw new IllegalArgumentException("bill amount must be positive");
		}
		if (agentAccountId == null && agentCommission.amount().signum() != 0) {
			throw new IllegalArgumentException("a non-zero commission requires an agent account");
		}
		if (agentCommission.amount().compareTo(feeAmount.amount()) > 0) {
			throw new IllegalArgumentException("commission must not exceed the fee");
		}
	}

	/** The payer covers the bill plus fee. Commission comes from that fee. */
	public Money totalAmount() {
		return Money.of(billAmount.amount().add(feeAmount.amount()));
	}
}
