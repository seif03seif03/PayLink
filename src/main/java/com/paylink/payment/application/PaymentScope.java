package com.paylink.payment.application;

import java.util.UUID;

public record PaymentScope(UUID customerId, UUID agentId) {
}
