package com.paylink.biller.integration;

import com.fasterxml.jackson.annotation.JsonIgnoreProperties;
import java.math.BigDecimal;

@JsonIgnoreProperties(ignoreUnknown = true)
public record ProviderResponse(
		String status,
		String paymentReference,
		String billerReference,
		String customerName,
		BigDecimal amount,
		String currency,
		String eventId,
		String message) {
}
