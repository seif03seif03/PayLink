package com.paylink.catalog.domain;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.time.format.DateTimeParseException;
import java.util.ArrayList;
import java.util.Collections;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.regex.Pattern;

public class CatalogInputValidator {

	public Map<String, String> validate(BillerService service, Map<String, String> suppliedValues) {
		if (service == null) {
			throw new IllegalArgumentException("service must not be null");
		}
		Map<String, String> values = suppliedValues == null ? Map.of() : suppliedValues;
		Map<String, String> errors = new LinkedHashMap<>();
		List<ServiceInputField> fields = new ArrayList<>(service.getInputFields());
		Set<String> knownNames = new HashSet<>();

		for (ServiceInputField field : fields) {
			knownNames.add(field.getFieldName());
			validateField(field, values.get(field.getFieldName()), errors);
		}
		for (String name : values.keySet()) {
			if (!knownNames.contains(name)) {
				errors.put(name, "Field is not accepted for this service");
			}
		}
		return Collections.unmodifiableMap(new LinkedHashMap<>(errors));
	}

	private void validateField(
			ServiceInputField field,
			String value,
			Map<String, String> errors) {
		if (value == null || value.isBlank()) {
			if (field.isRequired()) {
				errors.put(field.getFieldName(), "Field is required");
			}
			return;
		}

		try {
			validateType(field.getFieldType(), value);
			ValidationRule rule = field.getValidationRule();
			if (rule != null) {
				validateRule(rule, value);
			}
		} catch (IllegalArgumentException exception) {
			errors.put(field.getFieldName(), exception.getMessage());
		}
	}

	private void validateType(FieldType fieldType, String value) {
		switch (fieldType) {
			case TEXT, PHONE -> {
			}
			case EMAIL -> {
				if (!value.matches("^[^\\s@]+@[^\\s@]+\\.[^\\s@]+$")) {
					throw new IllegalArgumentException("Invalid email format");
				}
			}
			case NUMBER -> {
				BigDecimal number = parseNumber(value);
				if (number.stripTrailingZeros().scale() > 0) {
					throw new IllegalArgumentException("A whole number is required");
				}
			}
			case DECIMAL -> parseNumber(value);
			case DATE -> {
				try {
					LocalDate.parse(value);
				} catch (DateTimeParseException exception) {
					throw new IllegalArgumentException("Date must use ISO format yyyy-MM-dd", exception);
				}
			}
		}
	}

	private void validateRule(ValidationRule rule, String value) {
		if (rule.getMinLength() != null && value.length() < rule.getMinLength()) {
			throw new IllegalArgumentException("Value is shorter than the minimum length");
		}
		if (rule.getMaxLength() != null && value.length() > rule.getMaxLength()) {
			throw new IllegalArgumentException("Value exceeds the maximum length");
		}
		if (rule.getRegex() != null && !Pattern.matches(rule.getRegex(), value)) {
			throw new IllegalArgumentException("Value does not match the required format");
		}
		if (rule.getMinValue() != null || rule.getMaxValue() != null) {
			BigDecimal number = parseNumber(value);
			if (rule.getMinValue() != null && number.compareTo(rule.getMinValue()) < 0) {
				throw new IllegalArgumentException("Value is below the minimum");
			}
			if (rule.getMaxValue() != null && number.compareTo(rule.getMaxValue()) > 0) {
				throw new IllegalArgumentException("Value exceeds the maximum");
			}
		}
	}

	private BigDecimal parseNumber(String value) {
		try {
			return new BigDecimal(value);
		} catch (NumberFormatException exception) {
			throw new IllegalArgumentException("A numeric value is required", exception);
		}
	}
}
