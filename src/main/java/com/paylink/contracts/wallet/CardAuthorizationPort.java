package com.paylink.contracts.wallet;

import com.paylink.contracts.common.Money;

/** Payment-provider boundary. Implementations must make authorization idempotent by operation ID. */
public interface CardAuthorizationPort {
	CardAuthorizationResult authorize(String paymentToken, Money amount, String operationId);
}
