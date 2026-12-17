package com.paylink.contracts.payment;

import java.time.Instant;

import com.paylink.contracts.biller.ProviderOutcomeType;

/** Authoritative outcome supplied by Biller Integration or Reconciliation. */
public record PaymentResolution(String paymentReference, String sourceEventId,
		ResolutionSource source, ProviderOutcomeType outcome, String providerReference,
		String reason, Instant receivedAt) {
}
