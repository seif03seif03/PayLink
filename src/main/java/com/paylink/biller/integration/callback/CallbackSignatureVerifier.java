package com.paylink.biller.integration.callback;

import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.util.HexFormat;
import javax.crypto.Mac;
import javax.crypto.spec.SecretKeySpec;

public class CallbackSignatureVerifier {

	public boolean isValid(
			TopUpNetCallbackRequest request,
			String signature,
			String secret) {
		if (signature == null || secret == null || secret.isBlank()) {
			return false;
		}
		try {
			String canonical = request.eventId() + "\n"
					+ request.paymentReference() + "\n"
					+ request.status().trim().toUpperCase(java.util.Locale.ROOT) + "\n"
					+ request.amount().setScale(2).toPlainString() + "\n"
					+ request.timestamp();
			Mac mac = Mac.getInstance("HmacSHA256");
			mac.init(new SecretKeySpec(secret.getBytes(StandardCharsets.UTF_8), "HmacSHA256"));
			byte[] expected = mac.doFinal(canonical.getBytes(StandardCharsets.UTF_8));
			byte[] supplied;
			try {
				supplied = HexFormat.of().parseHex(signature);
			} catch (IllegalArgumentException exception) {
				return false;
			}
			return MessageDigest.isEqual(expected, supplied);
		} catch (java.security.GeneralSecurityException exception) {
			throw new IllegalStateException("Unable to verify TopUpNet callback signature", exception);
		}
	}
}
