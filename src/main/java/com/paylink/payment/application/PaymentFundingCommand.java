package com.paylink.payment.application;

import java.util.Objects;
import java.util.UUID;

import com.paylink.contracts.common.Money;

/** Snapshotted amounts and payee identity used for one payment's wallet lifecycle. */
public record PaymentFundingCommand(UUID accountId, UUID paymentId, UUID agentAccountId,
		Money billAmount, Money feeAmount) {
	public PaymentFundingCommand {
		Objects.requireNonNull(accountId, "accountId must not be null");
		Objects.requireNonNull(paymentId, "paymentId must not be null");
		Objects.requireNonNull(billAmount, "billAmount must not be null");
		Objects.requireNonNull(feeAmount, "feeAmount must not be null");
		if (billAmount.amount().signum() == 0) {
			throw new IllegalArgumentException("billAmount must be positive");
		}
	}

	/** An agent pays out of their own wallet on behalf of the customer (D-06). */
	public UUID payerAccountId() {
		return Objects.requireNonNullElse(agentAccountId, accountId);
	}

	public Money totalAmount() {
		return Money.of(billAmount.amount().add(feeAmount.amount()));
	}
}
