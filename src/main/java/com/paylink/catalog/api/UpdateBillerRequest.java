package com.paylink.catalog.api;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;

public record UpdateBillerRequest(@NotBlank @Size(max = 255) String name) {
}
