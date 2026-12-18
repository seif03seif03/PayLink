package com.paylink.account.api;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;

public record VerificationSubmissionRequest(@NotBlank @Size(max = 100) String simulatedId) {
}
