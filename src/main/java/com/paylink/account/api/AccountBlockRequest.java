package com.paylink.account.api;

import java.time.Instant;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;

public record AccountBlockRequest(Instant blockedUntil,
		@NotBlank @Size(max = 1000) String reason,
		@NotBlank @Size(max = 200) String operationId) {
}
