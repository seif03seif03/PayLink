package com.paylink.biller.integration;

import com.fasterxml.jackson.annotation.JsonProperty;
import java.math.BigDecimal;
import java.nio.charset.StandardCharsets;
import java.util.HexFormat;
import java.util.Map;
import java.util.TreeMap;
import javax.crypto.Mac;
import javax.crypto.spec.SecretKeySpec;

import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Component;
import org.springframework.web.client.RestClient;
import org.springframework.web.client.RestClientException;

@Component
public class ElectroCoAdapter implements BillerGatewayAdapter {

	private final RestClient restClient;
	private final String protocolVersion;
	private final String signingSecret;
	private final String apiToken;

	public ElectroCoAdapter(
			@Value("${paylink.billers.electroco.base-url:http://localhost:8091}") String baseUrl,
			@Value("${paylink.billers.electroco.protocol:v1}") String protocolVersion,
			@Value("${paylink.billers.electroco.signing-secret:}") String signingSecret,
			@Value("${paylink.billers.electroco.api-token:}") String apiToken) {
		if (!"v1".equalsIgnoreCase(protocolVersion) && !"v2".equalsIgnoreCase(protocolVersion)) {
			throw new IllegalArgumentException("ElectroCo protocol must be v1 or v2");
		}
		this.restClient = BillerRestClientFactory.create(baseUrl);
		this.protocolVersion = protocolVersion;
		this.signingSecret = signingSecret;
		this.apiToken = apiToken;
	}

	@Override
	public java.util.Set<String> billerCodes() {
		return java.util.Set.of("ELECTROCO");
	}

	@Override
	public InquiryResult inquire(InquiryRequest request) {
		try {
			boolean versionTwo = "v2".equalsIgnoreCase(protocolVersion);
			RestClient.RequestBodySpec requestSpec = restClient.post()
					.uri(versionTwo ? "/v2/inquiries" : "/v1/inquiries")
					.header("Authorization", bearerToken());
			if (versionTwo) {
				if (signingSecret == null || signingSecret.isBlank()) {
					throw new IllegalStateException("ElectroCo v2 requires a configured signing secret");
				}
				requestSpec.header(
						"X-PayLink-Signature",
						signInquiry(request.serviceCode(), request.customerInputs(), signingSecret));
			}
			ProviderResponse response = versionTwo
					? fromV2(requestSpec.body(new ElectroV2InquiryBody(request.serviceCode(), request.customerInputs()))
							.retrieve().body(ElectroV2Response.class))
					: requestSpec.body(new ElectroInquiryBody(request.serviceCode(), request.customerInputs()))
							.retrieve().body(ProviderResponse.class);
			if (response == null || response.amount() == null) {
				throw new BillerCommunicationException("ElectroCo inquiry response was incomplete", null);
			}
			if (ProviderOutcomeMapper.map(response, "INQUIRY").type()
					!= ProviderOutcomeType.COMPLETED) {
				throw new BillerCommunicationException("ElectroCo inquiry was not successful", null);
			}
			BigDecimal amount = versionTwo ? amountFromPiasters(response.amount()) : response.amount();
			return new InquiryResult(
					response.billerReference(),
					response.customerName(),
					amount,
					versionTwo ? "EGP" : response.currency(),
					response.message());
		} catch (RestClientException exception) {
			throw new BillerCommunicationException("ElectroCo inquiry failed", exception);
		}
	}

	@Override
	public ProviderOutcome submit(PaymentSubmission submission) {
		if ("v2".equalsIgnoreCase(protocolVersion)) {
			return submitVersionTwo(submission);
		}
		try {
			ProviderResponse response = restClient.post()
					.uri("/v1/payments")
					.header("Authorization", bearerToken())
					.body(new ElectroPaymentBody(
							submission.paymentReference(),
							submission.billerReference(),
							submission.billAmount(),
							submission.customerInputs()))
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
			boolean versionTwo = "v2".equalsIgnoreCase(protocolVersion);
			var request = restClient.get()
					.uri("/{version}/payments/{reference}",
							versionTwo ? "v2" : "v1",
							paymentReference)
					.header("Authorization", bearerToken());
			if (versionTwo) {
				requireSigningSecret();
				request.header("X-PayLink-Signature", hmac("STATUS\n" + paymentReference, signingSecret));
			}
			ProviderResponse response = versionTwo
					? fromV2(request.retrieve().body(ElectroV2Response.class))
					: request.retrieve().body(ProviderResponse.class);
			return ProviderOutcomeMapper.map(response, paymentReference);
		} catch (RestClientException exception) {
			return unknownOutcome(paymentReference, exception);
		}
	}

	private ProviderOutcome submitVersionTwo(PaymentSubmission submission) {
		requireSigningSecret();
		BigDecimal piasters = submission.billAmount().movePointRight(2);
		if (piasters.stripTrailingZeros().scale() > 0) {
			throw new IllegalArgumentException("ElectroCo v2 amount must convert to whole piasters");
		}
		long amountPiasters = piasters.longValueExact();
		String signature = sign(
				submission.paymentReference(),
				submission.billerReference(),
				amountPiasters,
				submission.customerInputs(),
				signingSecret);
		try {
			ElectroV2Response response = restClient.post()
					.uri("/v2/payments")
					.header("Authorization", bearerToken())
					.header("X-PayLink-Signature", signature)
					.body(new ElectroV2PaymentBody(
							submission.paymentReference(),
							submission.billerReference(),
							amountPiasters,
							submission.customerInputs()))
					.retrieve()
					.body(ElectroV2Response.class);
			return ProviderOutcomeMapper.map(fromV2(response), submission.paymentReference());
		} catch (RestClientException exception) {
			return unknownOutcome(submission.paymentReference(), exception);
		}
	}

	private String bearerToken() {
		if (apiToken == null || apiToken.isBlank()) {
			throw new IllegalStateException("ElectroCo API token is not configured");
		}
		return "Bearer " + apiToken;
	}

	private void requireSigningSecret() {
		if (signingSecret == null || signingSecret.isBlank()) {
			throw new IllegalStateException("ElectroCo v2 requires a configured signing secret");
		}
	}

	private ProviderResponse fromV2(ElectroV2Response response) {
		return response == null ? null : new ProviderResponse(response.status(), response.paymentReference(),
				response.billerReference(), response.customerName(), response.amountPiasters(), "EGP",
				response.eventId(), response.message());
	}

	private static String sign(
			String paymentReference,
			String billerReference,
			long amountPiasters,
			Map<String, String> customerInputs,
			String secret) {
		String canonicalInputs = new TreeMap<>(customerInputs).entrySet().stream()
				.map(entry -> entry.getKey() + "=" + entry.getValue())
				.collect(java.util.stream.Collectors.joining("&"));
		String payload = paymentReference + "\n" + billerReference + "\n"
				+ amountPiasters + "\n" + canonicalInputs;
		return hmac(payload, secret);
	}

	private static String signInquiry(
			String serviceCode,
			Map<String, String> customerInputs,
			String secret) {
		String canonicalInputs = new TreeMap<>(customerInputs).entrySet().stream()
				.map(entry -> entry.getKey() + "=" + entry.getValue())
				.collect(java.util.stream.Collectors.joining("&"));
		return hmac("INQUIRY\n" + serviceCode + "\n" + canonicalInputs, secret);
	}

	private static String hmac(String payload, String secret) {
		try {
			Mac mac = Mac.getInstance("HmacSHA256");
			mac.init(new SecretKeySpec(secret.getBytes(StandardCharsets.UTF_8), "HmacSHA256"));
			return HexFormat.of().formatHex(mac.doFinal(payload.getBytes(StandardCharsets.UTF_8)));
		} catch (java.security.GeneralSecurityException exception) {
			throw new IllegalStateException("Unable to sign ElectroCo request", exception);
		}
	}

	private BigDecimal amountFromPiasters(BigDecimal piasters) {
		if (piasters.stripTrailingZeros().scale() > 0) {
			throw new BillerCommunicationException("ElectroCo v2 returned fractional piasters", null);
		}
		return piasters.movePointLeft(2);
	}

	private ProviderOutcome unknownOutcome(String reference, RestClientException exception) {
		return new ProviderOutcome(
				ProviderOutcomeType.UNKNOWN,
				reference,
				null,
				null,
				"ElectroCo response is uncertain: " + exception.getClass().getSimpleName());
	}

	private record ElectroInquiryBody(
			String serviceCode,
			Map<String, String> customerInputs) {
	}

	private record ElectroPaymentBody(
			String paymentReference,
			String billerReference,
			BigDecimal amount,
			Map<String, String> customerInputs) {
	}

	private record ElectroV2PaymentBody(
			@JsonProperty("payment_reference") String paymentReference,
			@JsonProperty("biller_reference") String billerReference,
			@JsonProperty("amount_piasters") long amountPiasters,
			@JsonProperty("customer_inputs") Map<String, String> customerInputs) {
	}

	private record ElectroV2InquiryBody(@JsonProperty("service_code") String serviceCode,
			@JsonProperty("customer_inputs") Map<String, String> customerInputs) {
	}

	private record ElectroV2Response(String status, @JsonProperty("payment_reference") String paymentReference,
			@JsonProperty("biller_reference") String billerReference, @JsonProperty("customer_name") String customerName,
			@JsonProperty("amount_piasters") BigDecimal amountPiasters, @JsonProperty("event_id") String eventId,
			String message) {
	}
}
