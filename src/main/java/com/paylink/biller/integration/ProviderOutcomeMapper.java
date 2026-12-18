package com.paylink.biller.integration;

import java.util.Locale;

final class ProviderOutcomeMapper {

	private ProviderOutcomeMapper() {
	}

	static ProviderOutcome map(ProviderResponse response, String paymentReference) {
		if (response == null || response.status() == null) {
			return new ProviderOutcome(
					ProviderOutcomeType.UNKNOWN,
					paymentReference,
					null,
					null,
					"Provider returned no definitive status");
		}
		ProviderOutcomeType type = switch (response.status().trim().toUpperCase(Locale.ROOT)) {
			case "SUCCESS", "COMPLETED", "SETTLED" -> ProviderOutcomeType.COMPLETED;
			case "FAILED", "REFUSED", "DECLINED", "NOT_RECEIVED" -> ProviderOutcomeType.FAILED;
			case "ACCEPTED", "PENDING" -> ProviderOutcomeType.ACCEPTED;
			default -> ProviderOutcomeType.UNKNOWN;
		};
		return new ProviderOutcome(
				type,
				response.paymentReference() == null ? paymentReference : response.paymentReference(),
				response.billerReference(),
				response.eventId(),
				response.message());
	}
}
