package com.paylink.payment.application;

import java.util.Map;
import java.util.Objects;
import java.util.UUID;

/** Client identity fields needed to bind one stored quote to an idempotent payment request. */
public record PaymentInitiationCommand(UUID accountId, UUID agentAccountId, UUID quoteId,
		String billerCode, String serviceCode, Map<String, String> customerInputs,
		String idempotencyKey) {
	public PaymentInitiationCommand {
		Objects.requireNonNull(accountId, "accountId must not be null");
		Objects.requireNonNull(quoteId, "quoteId must not be null");
		requireText(billerCode, "billerCode");
		requireText(serviceCode, "serviceCode");
		customerInputs = Map.copyOf(customerInputs);
		requireText(idempotencyKey, "idempotencyKey");
		if (idempotencyKey.length() > 255) {
			throw new IllegalArgumentException("idempotencyKey must not exceed 255 characters");
		}
	}

	public String customerInputFingerprint() {
		return BillInquiryService.fingerprint(customerInputs);
	}

	private static void requireText(String value, String name) {
		if (value == null || value.isBlank()) {
			throw new IllegalArgumentException(name + " must not be blank");
		}
	}
}
