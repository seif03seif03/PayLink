package com.paylink.biller.integration;

public interface BillerGateway {

	InquiryResult inquire(InquiryRequest request);

	ProviderOutcome submit(PaymentSubmission submission);

	ProviderOutcome queryStatus(String paymentReference);
}
