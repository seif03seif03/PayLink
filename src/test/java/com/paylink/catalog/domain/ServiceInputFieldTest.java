package com.paylink.catalog.domain;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.math.BigDecimal;

import org.junit.jupiter.api.Test;

class ServiceInputFieldTest {

	@Test
	void storesValidationMetadataWithoutBillerSpecificLogic() {
		ValidationRule rule = new ValidationRule(
				"^[0-9]{6,12}$",
				6,
				12,
				new BigDecimal("5.00"),
				new BigDecimal("10000.00"));

		ServiceInputField field = new ServiceInputField(
				"customerReference",
				"Customer reference",
				FieldType.TEXT,
				true,
				rule,
				1);

		assertEquals("customerReference", field.getFieldName());
		assertEquals("Customer reference", field.getLabel());
		assertEquals(FieldType.TEXT, field.getFieldType());
		assertTrue(field.isRequired());
		assertEquals("^[0-9]{6,12}$", field.getValidationRule().getRegex());
		assertEquals(6, field.getValidationRule().getMinLength());
		assertEquals(12, field.getValidationRule().getMaxLength());
		assertEquals(new BigDecimal("5.00"), field.getValidationRule().getMinValue());
		assertEquals(new BigDecimal("10000.00"), field.getValidationRule().getMaxValue());
		assertEquals(1, field.getDisplayOrder());
	}
}
