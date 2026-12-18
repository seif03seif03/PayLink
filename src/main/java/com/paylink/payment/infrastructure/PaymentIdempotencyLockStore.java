package com.paylink.payment.infrastructure;

import java.util.UUID;

public interface PaymentIdempotencyLockStore {
	int createIfAbsent(UUID accountId);
}
