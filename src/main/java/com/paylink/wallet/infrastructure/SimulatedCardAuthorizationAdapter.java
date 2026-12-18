package com.paylink.wallet.infrastructure;

import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.util.HexFormat;

import com.paylink.contracts.common.Money;
import com.paylink.contracts.wallet.CardAuthorizationPort;
import com.paylink.contracts.wallet.CardAuthorizationResult;
import org.springframework.stereotype.Component;

/** Local test gateway. Only explicit simulator tokens are approved; no card data is stored. */
@Component
public class SimulatedCardAuthorizationAdapter implements CardAuthorizationPort {
	@Override
	public CardAuthorizationResult authorize(String paymentToken, Money amount, String operationId) {
		if ("SIMULATED_APPROVED".equals(paymentToken)) {
			return new CardAuthorizationResult(true, reference(operationId));
		}
		return new CardAuthorizationResult(false, null);
	}

	private String reference(String operationId) {
		try {
			byte[] digest = MessageDigest.getInstance("SHA-256")
					.digest(operationId.getBytes(StandardCharsets.UTF_8));
			return "SIM-" + HexFormat.of().formatHex(digest, 0, 12);
		} catch (NoSuchAlgorithmException exception) {
			throw new IllegalStateException("SHA-256 unavailable", exception);
		}
	}
}
