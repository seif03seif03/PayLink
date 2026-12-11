package com.paylink.catalog.api;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;

public record CreateBillerRequest(
		@NotBlank @Size(max = 100) String code,
		@NotBlank @Size(max = 255) String name) {
}
