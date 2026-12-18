package com.paylink.account.api;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;

public record VerificationDecisionRequest(boolean approved,
		@NotBlank @Size(max = 1000) String reason) {
}
