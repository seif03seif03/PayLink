package com.paylink.payment.application;

import java.util.Map;
import java.util.Objects;
import java.util.UUID;

/** Customer-supplied identity and service inputs for a bill inquiry. */
public record InquiryCommand(UUID accountId, UUID agentAccountId, String billerCode,
		String serviceCode, Map<String, String> customerInputs) {
	public InquiryCommand {
		Objects.requireNonNull(accountId, "accountId must not be null");
		requireText(billerCode, "billerCode");
		requireText(serviceCode, "serviceCode");
		customerInputs = Map.copyOf(Objects.requireNonNull(customerInputs,
				"customerInputs must not be null"));
	}

	private static void requireText(String value, String name) {
		if (value == null || value.isBlank()) {
			throw new IllegalArgumentException(name + " must not be blank");
		}
	}
}
