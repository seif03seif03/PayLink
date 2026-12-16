package com.paylink.catalog.api;

import com.paylink.catalog.domain.FieldType;
import java.math.BigDecimal;

import jakarta.validation.constraints.DecimalMin;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.PositiveOrZero;
import jakarta.validation.constraints.Size;

public record CreateInputFieldRequest(
		@NotBlank @Size(max = 100) String fieldName,
		@NotBlank @Size(max = 255) String label,
		@NotNull FieldType fieldType,
		boolean required,
		@Size(max = 500) String regex,
		@PositiveOrZero Integer minLength,
		@PositiveOrZero Integer maxLength,
		@DecimalMin("0.00") BigDecimal minValue,
		@DecimalMin("0.00") BigDecimal maxValue,
		@PositiveOrZero int displayOrder) {
}
