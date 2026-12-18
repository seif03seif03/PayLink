package com.paylink.account.api;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;

public record AccountProfileRequest(@NotBlank @Size(max = 100) String displayName) {
}
