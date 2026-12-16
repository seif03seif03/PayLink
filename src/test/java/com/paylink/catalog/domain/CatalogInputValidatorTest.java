package com.paylink.catalog.domain;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.math.BigDecimal;
import java.util.Map;

import org.junit.jupiter.api.Test;

class CatalogInputValidatorTest {

	private final CatalogInputValidator validator = new CatalogInputValidator();

	@Test
	void acceptsValidRequiredFieldsAndOptionalOmissions() {
		BillerService service = serviceWithFields();

		Map<String, String> errors = validator.validate(
				service,
				Map.of("meterNumber", "123456", "amount", "10.00"));

		assertTrue(errors.isEmpty());
	}

	@Test
	void reportsMissingRequiredUnexpectedAndOutOfRangeValues() {
		BillerService service = serviceWithFields();

		Map<String, String> errors = validator.validate(
				service,
				Map.of("amount", "4.99", "unexpected", "value"));

		assertEquals("Field is required", errors.get("meterNumber"));
		assertEquals("Value is below the minimum", errors.get("amount"));
		assertEquals("Field is not accepted for this service", errors.get("unexpected"));
	}

	@Test
	void rejectsMalformedTypedValues() {
		BillerService service = new BillerService(
				"POWER",
				"Electricity",
				new BigDecimal("1.00"),
				new BigDecimal("100.00"),
				true);
		service.addInputField(new ServiceInputField(
				"billingDate",
				"Billing date",
				FieldType.DATE,
				true,
				null,
				0));

		Map<String, String> errors = validator.validate(
				service,
				Map.of("billingDate", "12/11/2026"));

		assertEquals("Date must use ISO format yyyy-MM-dd", errors.get("billingDate"));
	}

	private BillerService serviceWithFields() {
		BillerService service = new BillerService(
				"POWER",
				"Electricity",
				new BigDecimal("5.00"),
				new BigDecimal("10000.00"),
				true);
		service.addInputField(new ServiceInputField(
				"meterNumber",
				"Meter number",
				FieldType.TEXT,
				true,
				new ValidationRule("^[0-9]{6}$", 6, 6, null, null),
				0));
		service.addInputField(new ServiceInputField(
				"amount",
				"Amount",
				FieldType.DECIMAL,
				true,
				new ValidationRule(null, null, null, new BigDecimal("5.00"), new BigDecimal("10000.00")),
				1));
		return service;
	}
}
