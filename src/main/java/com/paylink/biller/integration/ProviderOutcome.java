package com.paylink.biller.integration;

import java.util.Objects;

public record ProviderOutcome(
		ProviderOutcomeType type,
		String paymentReference,
		String billerReference,
		String eventId,
		String message) {

	public ProviderOutcome {
		Objects.requireNonNull(type, "type must not be null");
		if (paymentReference == null || paymentReference.isBlank()) {
			throw new IllegalArgumentException("paymentReference must not be blank");
		}
	}
}
