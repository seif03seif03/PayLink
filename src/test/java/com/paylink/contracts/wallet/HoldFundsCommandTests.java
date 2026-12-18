package com.paylink.contracts.wallet;

import static org.junit.jupiter.api.Assertions.assertThrows;

import java.math.BigDecimal;
import java.util.UUID;

import org.junit.jupiter.api.Test;

import com.paylink.contracts.common.Money;

class HoldFundsCommandTests {

	@Test
	void rejectsMissingIdentifiersAndZeroAmount() {
		Money amount = Money.of(new BigDecimal("10.00"));
		assertThrows(NullPointerException.class,
				() -> new HoldFundsCommand(null, UUID.randomUUID(), amount, "hold-1"));
		assertThrows(IllegalArgumentException.class,
				() -> new HoldFundsCommand(UUID.randomUUID(), UUID.randomUUID(),
						Money.of(BigDecimal.ZERO), "hold-1"));
		assertThrows(IllegalArgumentException.class,
				() -> new HoldFundsCommand(UUID.randomUUID(), UUID.randomUUID(), amount, " "));
	}
}
