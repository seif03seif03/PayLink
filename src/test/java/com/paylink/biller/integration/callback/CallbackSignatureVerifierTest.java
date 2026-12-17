package com.paylink.biller.integration.callback;

import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.math.BigDecimal;
import java.nio.charset.StandardCharsets;
import java.util.HexFormat;
import javax.crypto.Mac;
import javax.crypto.spec.SecretKeySpec;

import org.junit.jupiter.api.Test;

class CallbackSignatureVerifierTest {

	private final CallbackSignatureVerifier verifier = new CallbackSignatureVerifier();

	@Test
	void validatesCanonicalHmacAndRejectsTampering() throws Exception {
		TopUpNetCallbackRequest request = new TopUpNetCallbackRequest(
				"event-1",
				"payment-1",
				"SUCCESS",
				new BigDecimal("25.00"),
				"settled",
				1_797_000_000_000L);
		String signature = signature(request, "local-test-secret");

		assertTrue(verifier.isValid(request, signature, "local-test-secret"));
		assertFalse(verifier.isValid(request, signature, "wrong-secret"));
		assertFalse(verifier.isValid(request, "not-hex", "local-test-secret"));
	}

	private String signature(TopUpNetCallbackRequest request, String secret) throws Exception {
		String canonical = request.eventId() + "\n"
				+ request.paymentReference() + "\n"
				+ request.status().trim().toUpperCase(java.util.Locale.ROOT) + "\n"
				+ request.amount().setScale(2).toPlainString() + "\n"
				+ request.timestamp();
		Mac mac = Mac.getInstance("HmacSHA256");
		mac.init(new SecretKeySpec(secret.getBytes(StandardCharsets.UTF_8), "HmacSHA256"));
		return HexFormat.of().formatHex(mac.doFinal(canonical.getBytes(StandardCharsets.UTF_8)));
	}
}
