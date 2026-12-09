package com.paylink.contracts.payment;

import java.util.UUID;

/** Implemented by Payment Processing persistence; a quote can be consumed once only. */
public interface QuotePort {
	QuoteSnapshot findUsable(UUID quoteId, UUID accountId);

	void markConsumed(UUID quoteId, UUID paymentId);
}
