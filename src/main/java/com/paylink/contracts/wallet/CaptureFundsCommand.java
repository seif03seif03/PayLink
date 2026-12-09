package com.paylink.contracts.wallet;

import java.util.UUID;

public record CaptureFundsCommand(UUID paymentId, String operationId) {
}
