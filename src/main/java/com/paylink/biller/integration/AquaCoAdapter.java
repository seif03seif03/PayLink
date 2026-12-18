package com.paylink.biller.integration;

import java.io.IOException;
import java.io.StringReader;
import java.math.BigDecimal;
import java.util.Map;
import java.util.Set;
import java.util.TreeMap;

import javax.xml.XMLConstants;
import javax.xml.parsers.DocumentBuilderFactory;
import javax.xml.parsers.ParserConfigurationException;

import org.springframework.beans.factory.annotation.Value;
import org.springframework.http.MediaType;
import org.springframework.stereotype.Component;
import org.springframework.web.client.RestClient;
import org.springframework.web.client.RestClientException;
import org.w3c.dom.Document;
import org.xml.sax.InputSource;
import org.xml.sax.SAXException;

@Component
public class AquaCoAdapter implements BillerGatewayAdapter {

	private final RestClient restClient;
	private final String apiToken;

	public AquaCoAdapter(
			@Value("${paylink.billers.aquaco.base-url:http://localhost:8092}") String baseUrl,
			@Value("${paylink.billers.aquaco.api-token:}") String apiToken) {
		this.restClient = BillerRestClientFactory.create(baseUrl);
		this.apiToken = apiToken;
	}

	@Override
	public Set<String> billerCodes() {
		return Set.of("AQUACO");
	}

	@Override
	public InquiryResult inquire(InquiryRequest request) {
		try {
			String response = restClient.post()
					.uri("/soap")
					.header("Authorization", bearerToken())
					.contentType(MediaType.TEXT_XML)
					.body(inquiryEnvelope(request))
					.retrieve()
					.body(String.class);
			Document document = parse(response);
			if (outcomeType(text(document, "Status")) != ProviderOutcomeType.COMPLETED) {
				throw new BillerCommunicationException("AquaCo inquiry was not successful", null);
			}
			return new InquiryResult(
					text(document, "BillerReference"),
					text(document, "CustomerName"),
					new BigDecimal(text(document, "Amount")),
					"EGP",
					text(document, "Message"));
		} catch (RestClientException | ParserConfigurationException | SAXException | IOException
				| NumberFormatException exception) {
			throw new BillerCommunicationException("AquaCo inquiry failed", exception);
		}
	}

	@Override
	public ProviderOutcome submit(PaymentSubmission submission) {
		try {
			String response = restClient.post()
					.uri("/soap")
					.header("Authorization", bearerToken())
					.contentType(MediaType.TEXT_XML)
					.body(paymentEnvelope(submission))
					.retrieve()
					.body(String.class);
			Document document = parse(response);
			return new ProviderOutcome(
					outcomeType(text(document, "Status")),
					submission.paymentReference(),
					text(document, "BillerReference"),
					text(document, "EventId"),
					text(document, "Message"));
		} catch (RestClientException | ParserConfigurationException | SAXException | IOException
				| NumberFormatException exception) {
			return unknownOutcome(submission.paymentReference(), exception);
		}
	}

	@Override
	public ProviderOutcome queryStatus(String paymentReference) {
		String envelope = "<StatusQuery><PaymentReference>" + escape(paymentReference)
				+ "</PaymentReference></StatusQuery>";
		try {
			String response = restClient.post()
					.uri("/soap")
					.header("Authorization", bearerToken())
					.contentType(MediaType.TEXT_XML)
					.body(envelope)
					.retrieve()
					.body(String.class);
			Document document = parse(response);
			return new ProviderOutcome(
					outcomeType(text(document, "Status")),
					paymentReference,
					text(document, "BillerReference"),
					text(document, "EventId"),
					text(document, "Message"));
		} catch (RestClientException | ParserConfigurationException | SAXException | IOException
				| NumberFormatException exception) {
			return unknownOutcome(paymentReference, exception);
		}
	}

	private String bearerToken() {
		if (apiToken == null || apiToken.isBlank()) {
			throw new IllegalStateException("AquaCo API token is not configured");
		}
		return "Bearer " + apiToken;
	}

	private static Document parse(String response)
			throws ParserConfigurationException, IOException, SAXException {
		if (response == null || response.isBlank()) {
			throw new SAXException("AquaCo response was empty");
		}
		DocumentBuilderFactory factory = DocumentBuilderFactory.newInstance();
		factory.setFeature("http://apache.org/xml/features/disallow-doctype-decl", true);
		factory.setFeature("http://xml.org/sax/features/external-general-entities", false);
		factory.setFeature("http://xml.org/sax/features/external-parameter-entities", false);
		factory.setXIncludeAware(false);
		factory.setExpandEntityReferences(false);
		factory.setAttribute(XMLConstants.ACCESS_EXTERNAL_DTD, "");
		factory.setAttribute(XMLConstants.ACCESS_EXTERNAL_SCHEMA, "");
		return factory.newDocumentBuilder().parse(new InputSource(new StringReader(response)));
	}

	private static String inquiryEnvelope(InquiryRequest request) {
		StringBuilder xml = new StringBuilder("<Inquiry><ServiceCode>")
				.append(escape(request.serviceCode()))
				.append("</ServiceCode><Inputs>");
		appendInputs(xml, request.customerInputs());
		return xml.append("</Inputs></Inquiry>").toString();
	}

	private static String paymentEnvelope(PaymentSubmission submission) {
		StringBuilder xml = new StringBuilder("<Payment><PaymentReference>")
				.append(escape(submission.paymentReference()))
				.append("</PaymentReference><BillerReference>")
				.append(escape(submission.billerReference()))
				.append("</BillerReference><Amount>")
				.append(submission.billAmount().toPlainString())
				.append("</Amount><Inputs>");
		appendInputs(xml, submission.customerInputs());
		return xml.append("</Inputs></Payment>").toString();
	}

	private static void appendInputs(StringBuilder xml, Map<String, String> inputs) {
		new TreeMap<>(inputs).forEach((name, value) -> xml.append("<Input name=\"")
				.append(escape(name))
				.append("\">")
				.append(escape(value))
				.append("</Input>"));
	}

	private static String text(Document document, String tagName) throws SAXException {
		org.w3c.dom.Node node = document.getElementsByTagName(tagName).item(0);
		if (node == null || node.getTextContent().isBlank()) {
			if ("Message".equals(tagName) || "EventId".equals(tagName)) {
				return null;
			}
			throw new SAXException("AquaCo response did not contain " + tagName);
		}
		return node.getTextContent().trim();
	}

	private static ProviderOutcomeType outcomeType(String status) {
		ProviderResponse response = new ProviderResponse(
				status,
				null,
				null,
				null,
				null,
				null,
				null,
				null);
		return ProviderOutcomeMapper.map(response, "AQUA-RESPONSE").type();
	}

	private static String escape(String value) {
		return value.replace("&", "&amp;")
				.replace("<", "&lt;")
				.replace(">", "&gt;")
				.replace("\"", "&quot;")
				.replace("'", "&apos;");
	}

	private static ProviderOutcome unknownOutcome(String reference, Exception exception) {
		return new ProviderOutcome(
				ProviderOutcomeType.UNKNOWN,
				reference,
				null,
				null,
				"AquaCo response is uncertain: " + exception.getClass().getSimpleName());
	}
}
