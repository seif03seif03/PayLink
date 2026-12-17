package com.paylink.catalog.domain;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.math.BigDecimal;
import java.util.List;

import org.junit.jupiter.api.Test;

class BillerDomainTest {

	@Test
	void normalizesCodesAndProtectsServiceCollections() {
		Biller biller = new Biller("power", "Power Company", true);
		BillerService service = new BillerService(
				"electricity",
				"Electricity",
				new BigDecimal("5"),
				new BigDecimal("100"),
				true);
		biller.addService(service);

		assertEquals("POWER", biller.getCode());
		assertEquals("ELECTRICITY", service.getServiceCode());
		assertThrows(UnsupportedOperationException.class, () -> biller.getServices().clear());
	}

	@Test
	void rejectsInvalidAmountRangeAndSupportsActivationChanges() {
		assertThrows(
				IllegalArgumentException.class,
				() -> new BillerService(
						"POWER",
						"Electricity",
						new BigDecimal("101.00"),
						new BigDecimal("100.00"),
						true));

		BillerService service = new BillerService(
				"POWER",
				"Electricity",
				new BigDecimal("5.00"),
				new BigDecimal("100.00"),
				true);
		service.deactivate();
		assertFalse(service.isActive());
		service.activate();
		assertTrue(service.isActive());
		assertEquals(List.of(), service.getInputFields());
	}
}
