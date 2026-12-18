package com.paylink.catalog.api;

import java.math.BigDecimal;
import java.util.List;
import java.util.UUID;

public record BillerServiceView(
		UUID id,
		String serviceCode,
		String name,
		BigDecimal minimumAmount,
		BigDecimal maximumAmount,
		List<InputFieldView> inputFields) {

	public BillerServiceView {
		inputFields = List.copyOf(inputFields);
	}
}
