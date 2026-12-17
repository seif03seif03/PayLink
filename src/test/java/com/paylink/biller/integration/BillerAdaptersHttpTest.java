package com.paylink.biller.integration;

import static org.junit.jupiter.api.Assertions.assertEquals;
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

	@BeforeEach
	void startMockBillerServer() throws IOException {
		authenticated = new AtomicBoolean(true);
		signed = new AtomicBoolean(false);
		v2PaymentBody = new AtomicReference<>("");
		server = HttpServer.create(new InetSocketAddress("127.0.0.1", 0), 0);
		server.createContext("/v1/inquiries", exchange -> respondJson(
				exchange,
				"{\"status\":\"SUCCESS\",\"billerReference\":\"bill-1\","
						+ "\"customerName\":\"Customer\",\"amount\":25.50,\"currency\":\"EGP\"}"));
		server.createContext("/v2/inquiries", exchange -> respondJson(
				exchange,
				"{\"status\":\"SUCCESS\",\"billerReference\":\"bill-v2\","
						+ "\"customerName\":\"Customer\",\"amount\":2550,\"currency\":\"PIASTERS\"}"));
		server.createContext("/v2/payments", exchange -> {
			v2PaymentBody.set(new String(
					exchange.getRequestBody().readAllBytes(),
					StandardCharsets.UTF_8));
			signed.set(exchange.getRequestHeaders().getFirst("X-PayLink-Signature") != null);
			respondJson(
					exchange,
					"{\"status\":\"COMPLETED\",\"paymentReference\":\"pay-v2\","
							+ "\"billerReference\":\"bill-v2\"}");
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
	void convertsAndSignsElectroCoVersionTwoRequests() {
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
