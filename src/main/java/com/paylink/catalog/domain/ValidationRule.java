package com.paylink.catalog.domain;

import java.math.BigDecimal;
import java.util.regex.Pattern;
import java.util.regex.PatternSyntaxException;

import jakarta.persistence.Column;
import jakarta.persistence.Embeddable;

@Embeddable
public class ValidationRule {

	@Column(name = "regex")
	private String regex;

	@Column(name = "min_length")
	private Integer minLength;

	@Column(name = "max_length")
	private Integer maxLength;

	@Column(name = "min_value", precision = 12, scale = 2)
	private BigDecimal minValue;

	@Column(name = "max_value", precision = 12, scale = 2)
	private BigDecimal maxValue;

	protected ValidationRule() {
	}

	public ValidationRule(
			String regex,
			Integer minLength,
			Integer maxLength,
			BigDecimal minValue,
			BigDecimal maxValue) {
		this.regex = regex == null || regex.isBlank() ? null : regex;
		if (this.regex != null) {
			try {
				Pattern.compile(this.regex);
			} catch (PatternSyntaxException exception) {
				throw new IllegalArgumentException("regex is invalid", exception);
			}
		}
		if (minLength != null && minLength < 0 || maxLength != null && maxLength < 0) {
			throw new IllegalArgumentException("length limits must not be negative");
		}
		if (minLength != null && maxLength != null && minLength > maxLength) {
			throw new IllegalArgumentException("minLength must not exceed maxLength");
		}
		if (minValue != null && maxValue != null && minValue.compareTo(maxValue) > 0) {
			throw new IllegalArgumentException("minValue must not exceed maxValue");
		}
		this.minLength = minLength;
		this.maxLength = maxLength;
		this.minValue = minValue;
		this.maxValue = maxValue;
	}

	public String getRegex() {
		return regex;
	}

	public Integer getMinLength() {
		return minLength;
	}

	public Integer getMaxLength() {
		return maxLength;
	}

	public BigDecimal getMinValue() {
		return minValue;
	}

	public BigDecimal getMaxValue() {
		return maxValue;
	}
}
