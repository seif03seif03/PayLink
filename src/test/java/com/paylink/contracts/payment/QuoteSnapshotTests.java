package com.paylink.contracts.payment;

import static org.junit.jupiter.api.Assertions.assertThrows;

import java.math.BigDecimal;
import java.time.Instant;
import java.util.UUID;

import org.junit.jupiter.api.Test;

import com.paylink.contracts.common.Money;

class QuoteSnapshotTests {

	@Test
	void rejectsMismatchedTotalAndInvalidExpiry() {
		assertThrows(IllegalArgumentException.class,
				() -> quote(money("10.00"), money("2.00"), money("11.99"),
						Instant.parse("2026-12-16T10:00:00Z"), Instant.parse("2026-12-16T10:05:00Z")));
		assertThrows(IllegalArgumentException.class,
				() -> quote(money("10.00"), money("2.00"), money("12.00"),
						Instant.parse("2026-12-16T10:00:00Z"), Instant.parse("2026-12-16T10:00:00Z")));
	}

	@Test
	void rejectsMissingRequiredIdentifiers() {
		assertThrows(NullPointerException.class,
				() -> new QuoteSnapshot(null, UUID.randomUUID(), null, UUID.randomUUID(), "BILLER",
						"SERVICE", "fingerprint", money("10.00"), money("2.00"), money("12.00"),
						"fee-rule", Instant.now(), Instant.now().plusSeconds(1)));
	}

	private QuoteSnapshot quote(Money bill, Money fee, Money total, Instant createdAt,
			Instant expiresAt) {
		return new QuoteSnapshot(UUID.randomUUID(), UUID.randomUUID(), null, UUID.randomUUID(),
				"BILLER", "SERVICE", "fingerprint", bill, fee, total, "fee-rule", createdAt,
				expiresAt);
	}

	private Money money(String value) {
		return Money.of(new BigDecimal(value));
	}
}
