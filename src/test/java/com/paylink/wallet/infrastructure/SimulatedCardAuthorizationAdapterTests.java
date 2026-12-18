package com.paylink.wallet.infrastructure;

import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;

import java.math.BigDecimal;

import com.paylink.contracts.common.Money;
import org.junit.jupiter.api.Test;

class SimulatedCardAuthorizationAdapterTests {
	private final SimulatedCardAuthorizationAdapter adapter = new SimulatedCardAuthorizationAdapter();

	@Test
	void approvesOnlyTheExplicitSimulatorApprovalToken() {
		var result = adapter.authorize("SIMULATED_APPROVED", Money.of(new BigDecimal("20.00")), "OP-1");

		org.junit.jupiter.api.Assertions.assertTrue(result.approved());
		assertNotNull(result.authorizationReference());
	}

	@Test
	void declinesOtherTokensWithoutAnAuthorizationReference() {
		var result = adapter.authorize("SIMULATED_DECLINED", Money.of(new BigDecimal("20.00")), "OP-2");

		assertFalse(result.approved());
		org.junit.jupiter.api.Assertions.assertNull(result.authorizationReference());
	}
}
