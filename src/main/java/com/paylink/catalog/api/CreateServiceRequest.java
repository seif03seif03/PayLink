package com.paylink.catalog.api;

import java.math.BigDecimal;

import jakarta.validation.constraints.DecimalMin;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;

public record CreateServiceRequest(
		@NotBlank @Size(max = 100) String serviceCode,
		@NotBlank @Size(max = 255) String name,
		@NotNull @DecimalMin("0.00") BigDecimal minimumAmount,
		@NotNull @DecimalMin("0.00") BigDecimal maximumAmount) {
}
