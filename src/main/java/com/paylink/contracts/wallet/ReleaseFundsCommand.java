package com.paylink.contracts.wallet;

import java.util.UUID;
import java.util.Objects;

public record ReleaseFundsCommand(UUID paymentId, String operationId, String reason) {
	public ReleaseFundsCommand {
		Objects.requireNonNull(paymentId, "paymentId must not be null");
		HoldFundsCommand.requireOperationId(operationId);
		if (reason == null || reason.isBlank()) {
			throw new IllegalArgumentException("reason must not be blank");
		}
	}
}
