package com.paylink.biller.integration;

import java.util.Map;
import java.util.Objects;

public record InquiryRequest(String billerCode, String serviceCode, Map<String, String> customerInputs) {

	public InquiryRequest {
		billerCode = requireText(billerCode, "billerCode");
		serviceCode = requireText(serviceCode, "serviceCode");
		customerInputs = Map.copyOf(Objects.requireNonNull(customerInputs, "customerInputs"));
	}

	private static String requireText(String value, String name) {
		if (value == null || value.isBlank()) {
			throw new IllegalArgumentException(name + " must not be blank");
		}
		return value.trim();
	}
}
