package com.paylink.account.api;

import java.util.UUID;

public record AccountProfileResponse(UUID accountId, String displayName) {
}
