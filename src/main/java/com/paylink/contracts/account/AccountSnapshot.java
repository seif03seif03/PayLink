package com.paylink.contracts.account;

import java.time.Instant;
import java.util.UUID;

public record AccountSnapshot(UUID accountId, AccountType accountType, AccountStatus status,
		VerificationLevel verificationLevel, Instant blockedUntil) {
}
