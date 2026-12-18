package com.paylink.biller.integration;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import com.sun.net.httpserver.HttpExchange;
import com.sun.net.httpserver.HttpServer;
import java.io.IOException;
import java.net.InetSocketAddress;
import java.nio.charset.StandardCharsets;
import java.util.concurrent.atomic.AtomicBoolean;
import java.util.concurrent.atomic.AtomicReference;

import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

class BillerAdaptersHttpTest {

	private HttpServer server;
	private String baseUrl;
	private AtomicBoolean authenticated;
	private AtomicBoolean signed;
	private AtomicReference<String> v2PaymentBody;
	private AtomicReference<String> v2InquiryBody;
	private AtomicReference<String> inquirySignature;
	private AtomicReference<String> paymentSignature;
	private AtomicReference<String> statusSignature;

	@BeforeEach
	void startMockBillerServer() throws IOException {
		authenticated = new AtomicBoolean(true);
		signed = new AtomicBoolean(false);
		v2PaymentBody = new AtomicReference<>("");
		v2InquiryBody = new AtomicReference<>("");
		inquirySignature = new AtomicReference<>("");
		paymentSignature = new AtomicReference<>("");
		statusSignature = new AtomicReference<>("");
		server = HttpServer.create(new InetSocketAddress("127.0.0.1", 0), 0);
		server.createContext("/v1/inquiries", exchange -> respondJson(
				exchange,
				"{\"status\":\"SUCCESS\",\"billerReference\":\"bill-1\","
						+ "\"customerName\":\"Customer\",\"amount\":25.50,\"currency\":\"EGP\"}"));
		server.createContext("/v2/inquiries", exchange -> {
			v2InquiryBody.set(new String(exchange.getRequestBody().readAllBytes(), StandardCharsets.UTF_8));
			inquirySignature.set(exchange.getRequestHeaders().getFirst("X-PayLink-Signature"));
			respondJson(exchange, "{\"status\":\"SUCCESS\",\"biller_reference\":\"bill-v2\","
					+ "\"customer_name\":\"Customer\",\"amount_piasters\":2550}");
		});
		server.createContext("/v2/payments", exchange -> {
			if ("GET".equals(exchange.getRequestMethod())) {
				statusSignature.set(exchange.getRequestHeaders().getFirst("X-PayLink-Signature"));
				respondJson(exchange, "{\"status\":\"COMPLETED\",\"payment_reference\":\"pay-v2\","
						+ "\"biller_reference\":\"bill-v2\"}");
				return;
			}
			v2PaymentBody.set(new String(
					exchange.getRequestBody().readAllBytes(),
					StandardCharsets.UTF_8));
			signed.set(exchange.getRequestHeaders().getFirst("X-PayLink-Signature") != null);
			paymentSignature.set(exchange.getRequestHeaders().getFirst("X-PayLink-Signature"));
			respondJson(
					exchange,
					"{\"status\":\"COMPLETED\",\"payment_reference\":\"pay-v2\","
							+ "\"biller_reference\":\"bill-v2\"}");
		});
		server.createContext("/soap", exchange -> respondXml(
				exchange,
				"<Response><Status>SETTLED</Status><BillerReference>bill-2</BillerReference>"
						+ "<CustomerName>Customer</CustomerName><Amount>30.00</Amount>"
						+ "<Message>ok</Message></Response>"));
		server.createContext("/payments", exchange -> respondJson(
				exchange,
				"{\"status\":\"ACCEPTED\",\"paymentReference\":\"pay-3\","
						+ "\"billerReference\":\"bill-3\"}"));
		server.start();
		baseUrl = "http://127.0.0.1:" + server.getAddress().getPort();
	}

	@AfterEach
	void stopMockBillerServer() {
		server.stop(0);
	}

	@Test
	void translatesRestSoapAndAsyncResponsesThroughTheSameContract() {
		ElectroCoAdapter electroCo = new ElectroCoAdapter(baseUrl, "v1", "", "mock-token");
		AquaCoAdapter aquaCo = new AquaCoAdapter(baseUrl, "mock-token");
		TopUpNetAdapter topUpNet = new TopUpNetAdapter(baseUrl, "mock-token");

		InquiryResult electroResult = electroCo.inquire(
				new InquiryRequest("ELECTROCO", "POWER", java.util.Map.of("meter", "123")));
		InquiryResult aquaResult = aquaCo.inquire(
				new InquiryRequest("AQUACO", "WATER", java.util.Map.of("account", "123")));
		ProviderOutcome topUpResult = topUpNet.submit(new PaymentSubmission(
				"TOPUPNET",
				"pay-3",
				"bill-3",
				new java.math.BigDecimal("5.00"),
				java.util.Map.of("phone", "01000000000")));

		assertEquals(new java.math.BigDecimal("25.50"), electroResult.billAmount());
		assertEquals(new java.math.BigDecimal("30.00"), aquaResult.billAmount());
		assertEquals(ProviderOutcomeType.ACCEPTED, topUpResult.type());
		assertTrue(authenticated.get());
	}

	@Test
	void convertsAndSignsElectroCoVersionTwoRequests() throws Exception {
		ElectroCoAdapter electroCo = new ElectroCoAdapter(
				baseUrl,
				"v2",
				"test-signing-secret",
				"mock-token");
		InquiryResult inquiry = electroCo.inquire(
				new InquiryRequest("ELECTROCO", "POWER", java.util.Map.of("meter", "123")));
		ProviderOutcome outcome = electroCo.submit(new PaymentSubmission(
				"ELECTROCO",
				"pay-v2",
				"bill-v2",
				new java.math.BigDecimal("10.25"),
				java.util.Map.of("meter", "123")));

		assertEquals(new java.math.BigDecimal("25.50"), inquiry.billAmount());
		assertEquals(ProviderOutcomeType.COMPLETED, outcome.type());
		assertTrue(signed.get());
		org.junit.jupiter.api.Assertions.assertTrue(v2PaymentBody.get().contains("\"amount_piasters\":1025"));
		assertTrue(v2PaymentBody.get().contains("\"payment_reference\":\"pay-v2\""));
		assertTrue(v2InquiryBody.get().contains("\"service_code\":\"POWER\""));
		assertTrue(v2InquiryBody.get().contains("\"customer_inputs\""));
		assertEquals(signature("INQUIRY\nPOWER\nmeter=123"), inquirySignature.get());
		assertEquals(signature("pay-v2\nbill-v2\n1025\nmeter=123"), paymentSignature.get());
		assertEquals(ProviderOutcomeType.COMPLETED, electroCo.queryStatus("pay-v2").type());
		assertEquals(signature("STATUS\npay-v2"), statusSignature.get());
	}

	private String signature(String payload) throws Exception {
		var mac = javax.crypto.Mac.getInstance("HmacSHA256");
		mac.init(new javax.crypto.spec.SecretKeySpec("test-signing-secret".getBytes(StandardCharsets.UTF_8),
				"HmacSHA256"));
		return java.util.HexFormat.of().formatHex(mac.doFinal(payload.getBytes(StandardCharsets.UTF_8)));
	}

	@Test
	void versionTwoRejectsFractionalPiastersAndMissingSigningSecret() {
		assertThrows(IllegalArgumentException.class, () -> new PaymentSubmission("ELECTROCO", "pay-fraction",
				"bill-v2", new java.math.BigDecimal("10.251"), java.util.Map.of("meter", "123")));
		var unsignedAdapter = new ElectroCoAdapter(baseUrl, "v2", "", "mock-token");
		assertThrows(IllegalStateException.class, () -> unsignedAdapter.queryStatus("pay-v2"));
	}

	private void respondJson(HttpExchange exchange, String body) throws IOException {
		respond(exchange, body, "application/json");
	}

	private void respondXml(HttpExchange exchange, String body) throws IOException {
		respond(exchange, body, "text/xml");
	}

	private void respond(HttpExchange exchange, String body, String contentType) throws IOException {
		if (!"Bearer mock-token".equals(exchange.getRequestHeaders().getFirst("Authorization"))) {
			authenticated.set(false);
		}
		byte[] response = body.getBytes(StandardCharsets.UTF_8);
		exchange.getResponseHeaders().set("Content-Type", contentType);
		exchange.sendResponseHeaders(200, response.length);
		try (var output = exchange.getResponseBody()) {
			output.write(response);
		}
	}
}
