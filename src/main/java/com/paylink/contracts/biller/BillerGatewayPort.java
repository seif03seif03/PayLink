package com.paylink.contracts.biller;

/** Owned by Biller Integration. Live-biller timeouts are returned as UNKNOWN. */
public interface BillerGatewayPort {
	InquiryResult inquire(InquiryRequest request);
	ProviderOutcome submit(PaymentSubmission submission);
	ProviderOutcome queryStatus(String paymentReference);
}
