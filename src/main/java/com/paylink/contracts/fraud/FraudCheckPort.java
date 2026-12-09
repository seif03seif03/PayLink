package com.paylink.contracts.fraud;

import java.util.UUID;
import com.paylink.contracts.common.Money;

/** Payment Processing records every attempt before invoking this port. */
public interface FraudCheckPort {
	FraudDecision check(UUID accountId, Money totalAmount, String paymentAttemptId);
}
