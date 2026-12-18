package com.paylink.biller.integration.callback;

import java.math.BigDecimal;
import java.util.Objects;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Positive;
import jakarta.validation.constraints.PositiveOrZero;
import jakarta.validation.constraints.Size;

public record TopUpNetCallbackRequest(
		@NotBlank @Size(max = 255) String eventId,
		@NotBlank @Size(max = 255) String paymentReference,
		@NotBlank @Size(max = 30) String status,
		@NotNull @Positive BigDecimal amount,
		@Size(max = 500) String message,
		@NotNull @PositiveOrZero Long timestamp) {

	public TopUpNetCallbackRequest {
		eventId = requireText(eventId, "eventId");
		paymentReference = requireText(paymentReference, "paymentReference");
		status = requireText(status, "status");
		Objects.requireNonNull(amount, "amount must not be null");
		Objects.requireNonNull(timestamp, "timestamp must not be null");
		if (amount.signum() <= 0 || amount.stripTrailingZeros().scale() > 2) {
			throw new IllegalArgumentException(
					"Callback amount must be positive with at most two decimal places");
		}
		if (timestamp < 0) {
			throw new IllegalArgumentException("Callback timestamp must not be negative");
		}
	}

	private static String requireText(String value, String name) {
		if (value == null || value.isBlank()) {
			throw new IllegalArgumentException(name + " must not be blank");
		}
		return value.trim();
	}
}
