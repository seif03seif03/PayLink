package com.paylink.catalog.api;

import com.paylink.catalog.domain.FieldType;
import java.math.BigDecimal;
import java.util.UUID;

public record InputFieldView(
		UUID id,
		String fieldName,
		String label,
		FieldType fieldType,
		boolean required,
		int displayOrder,
		Integer minLength,
		Integer maxLength,
		BigDecimal minValue,
		BigDecimal maxValue,
		String regex) {
}
