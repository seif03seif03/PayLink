package com.paylink.contracts.biller;

public record ProviderOutcome(ProviderOutcomeType type, String providerReference, String reason) {
}
