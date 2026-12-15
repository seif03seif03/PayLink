package com.paylink.contracts.payment;

import com.paylink.biller.integration.ProviderOutcomeType;
import com.paylink.biller.integration.resolution.ResolutionSource;
import java.math.BigDecimal;

public record PaymentResolution(
		String resolutionId,
		String paymentReference,
		ProviderOutcomeType outcome,
		BigDecimal billAmount,
		ResolutionSource source,
		String providerMessage) {
}
