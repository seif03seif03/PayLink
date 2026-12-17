package com.paylink.contracts.wallet;

import java.util.UUID;
import java.util.Objects;
import com.paylink.contracts.common.Money;

public record HoldFundsCommand(UUID accountId, UUID paymentId, Money amount, String operationId) {
	public HoldFundsCommand {
		Objects.requireNonNull(accountId, "accountId must not be null");
		Objects.requireNonNull(paymentId, "paymentId must not be null");
		Objects.requireNonNull(amount, "amount must not be null");
		if (amount.amount().signum() == 0) {
			throw new IllegalArgumentException("hold amount must be positive");
		}
		requireOperationId(operationId);
	}

	static void requireOperationId(String operationId) {
		if (operationId == null || operationId.isBlank()) {
			throw new IllegalArgumentException("operationId must not be blank");
		}
	}
}
