package com.paylink.biller.integration;

import java.util.Map;
import java.util.Set;

import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Component;
import org.springframework.web.client.RestClient;
import org.springframework.web.client.RestClientException;

@Component
public class TopUpNetAdapter implements BillerGatewayAdapter {

	private final RestClient restClient;
	private final String apiToken;

	public TopUpNetAdapter(
			@Value("${paylink.billers.topupnet.base-url:http://localhost:8093}") String baseUrl,
			@Value("${paylink.billers.topupnet.api-token:}") String apiToken) {
		this.restClient = BillerRestClientFactory.create(baseUrl);
		this.apiToken = apiToken;
	}

	@Override
	public Set<String> billerCodes() {
		return Set.of("TOPUPNET");
	}

	@Override
	public InquiryResult inquire(InquiryRequest request) {
		try {
			ProviderResponse response = restClient.post()
					.uri("/inquiries")
					.header("Authorization", bearerToken())
					.body(Map.of(
							"serviceCode", request.serviceCode(),
							"customerInputs", request.customerInputs()))
					.retrieve()
					.body(ProviderResponse.class);
			if (response == null || response.amount() == null) {
				throw new BillerCommunicationException("TopUpNet inquiry response was incomplete", null);
			}
			if (ProviderOutcomeMapper.map(response, "INQUIRY").type()
					!= ProviderOutcomeType.COMPLETED) {
				throw new BillerCommunicationException("TopUpNet inquiry was not successful", null);
			}
			return new InquiryResult(
					response.billerReference(),
					response.customerName(),
					response.amount(),
					response.currency(),
					response.message());
		} catch (RestClientException exception) {
			throw new BillerCommunicationException("TopUpNet inquiry failed", exception);
		}
	}

	@Override
	public ProviderOutcome submit(PaymentSubmission submission) {
		try {
			ProviderResponse response = restClient.post()
					.uri("/payments")
					.header("Authorization", bearerToken())
					.body(Map.of(
							"paymentReference", submission.paymentReference(),
							"billerReference", submission.billerReference(),
							"amount", submission.billAmount(),
							"customerInputs", submission.customerInputs()))
					.retrieve()
					.body(ProviderResponse.class);
			return ProviderOutcomeMapper.map(response, submission.paymentReference());
		} catch (RestClientException exception) {
			return unknownOutcome(submission.paymentReference(), exception);
		}
	}

	@Override
	public ProviderOutcome queryStatus(String paymentReference) {
		try {
			ProviderResponse response = restClient.get()
					.uri("/payments/{reference}", paymentReference)
					.header("Authorization", bearerToken())
					.retrieve()
					.body(ProviderResponse.class);
			return ProviderOutcomeMapper.map(response, paymentReference);
		} catch (RestClientException exception) {
			return unknownOutcome(paymentReference, exception);
		}
	}

	private String bearerToken() {
		if (apiToken == null || apiToken.isBlank()) {
			throw new IllegalStateException("TopUpNet API token is not configured");
		}
		return "Bearer " + apiToken;
	}

	private ProviderOutcome unknownOutcome(String reference, RestClientException exception) {
		return new ProviderOutcome(
				ProviderOutcomeType.UNKNOWN,
				reference,
				null,
				null,
				"TopUpNet response is uncertain: " + exception.getClass().getSimpleName());
	}
}
