package com.paylink.payment;

import jakarta.validation.constraints.NotNull;
import java.util.Map;
import java.util.UUID;

public record PaymentQuoteRequest(@NotNull UUID serviceId, @NotNull Map<String, String> customerInputs) {
}
