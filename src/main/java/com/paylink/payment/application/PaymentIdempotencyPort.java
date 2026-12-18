package com.paylink.payment.application;

import java.util.UUID;
import java.util.function.Supplier;

/** Serializes account payment initiation while resolving a durable idempotency key. */
public interface PaymentIdempotencyPort {
	PaymentIdempotencyResolution resolve(UUID accountId, String idempotencyKey,
			String requestFingerprint, Supplier<PaymentInitiationResult> firstRequest);
}
