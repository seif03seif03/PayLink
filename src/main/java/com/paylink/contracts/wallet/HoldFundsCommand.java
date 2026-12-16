package com.paylink.contracts.wallet;

import java.util.UUID;

import com.paylink.contracts.common.Money;

public record HoldFundsCommand(UUID accountId, UUID paymentId, Money amount, String operationId) {
}
