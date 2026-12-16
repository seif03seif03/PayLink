package com.paylink.contracts.wallet;

import java.util.UUID;

public record ReleaseFundsCommand(UUID paymentId, String operationId, String reason) {
}
