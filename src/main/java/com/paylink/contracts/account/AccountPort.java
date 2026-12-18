package com.paylink.contracts.account;

import java.time.Instant;
import java.util.UUID;

/** Owned and implemented by the Accounts module. */
public interface AccountPort {
	AccountSnapshot findRequired(UUID accountId);
	void blockUntil(UUID accountId, Instant blockedUntil, String reason, String operationId);
}
