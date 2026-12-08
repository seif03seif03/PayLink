package com.paylink.catalog.domain;

import java.math.BigDecimal;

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
		this.regex = regex;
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
