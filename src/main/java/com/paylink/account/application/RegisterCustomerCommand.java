package com.paylink.account.application;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;

public record RegisterCustomerCommand(@NotBlank @Size(max = 32) String phone,
		@NotBlank @Size(max = 100) String displayName,
		@NotBlank @Size(min = 8, max = 72) String password) {
}
