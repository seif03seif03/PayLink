package com.paylink.biller.integration;

import static org.junit.jupiter.api.Assertions.assertEquals;

import org.junit.jupiter.api.Test;

class ProviderOutcomeMapperTest {

	@Test
	void onlyExplicitProviderRefusalBecomesFailed() {
		assertEquals(
				ProviderOutcomeType.FAILED,
				ProviderOutcomeMapper.map(
						new ProviderResponse("REFUSED", null, null, null, null, null, null, null),
						"pay-1").type());
		assertEquals(
				ProviderOutcomeType.UNKNOWN,
				ProviderOutcomeMapper.map(
						new ProviderResponse("TEMPORARY_ERROR", null, null, null, null, null, null, null),
						"pay-1").type());
		assertEquals(
				ProviderOutcomeType.UNKNOWN,
				ProviderOutcomeMapper.map(null, "pay-1").type());
	}
}
