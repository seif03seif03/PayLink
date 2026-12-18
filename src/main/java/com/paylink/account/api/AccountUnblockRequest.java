package com.paylink.account.api;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;

public record AccountUnblockRequest(@NotBlank @Size(max = 1000) String reason,
		@NotBlank @Size(max = 200) String operationId) {
}
