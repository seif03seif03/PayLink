package com.paylink.contracts.payment;

import java.time.Instant;
import java.util.Objects;
import java.util.UUID;

/** Expected request identity and payment identity for one atomic quote consumption. */
public record QuoteConsumptionCommand(UUID quoteId, UUID accountId, UUID agentAccountId,
		UUID paymentId, String billerCode, String serviceCode, String customerInputFingerprint,
		Instant consumedAt) {
	public QuoteConsumptionCommand {
		Objects.requireNonNull(quoteId, "quoteId must not be null");
		Objects.requireNonNull(accountId, "accountId must not be null");
		Objects.requireNonNull(paymentId, "paymentId must not be null");
		if (billerCode == null || billerCode.isBlank()) {
			throw new IllegalArgumentException("billerCode must not be blank");
		}
		if (serviceCode == null || serviceCode.isBlank()) {
			throw new IllegalArgumentException("serviceCode must not be blank");
		}
		if (customerInputFingerprint == null || customerInputFingerprint.isBlank()) {
			throw new IllegalArgumentException("customerInputFingerprint must not be blank");
		}
		Objects.requireNonNull(consumedAt, "consumedAt must not be null");
	}
}
