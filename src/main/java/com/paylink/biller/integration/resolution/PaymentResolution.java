package com.paylink.biller.integration.resolution;

import com.paylink.biller.integration.ProviderOutcomeType;
import java.math.BigDecimal;

public record PaymentResolution(
		String eventId,
		String paymentReference,
		ProviderOutcomeType outcome,
		BigDecimal billAmount,
		ResolutionSource source,
		String message) {
}
