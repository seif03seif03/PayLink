package com.paylink.contracts.payment;

/** Implemented by Payment Processing persistence; a quote can be consumed once only. */
public interface QuotePort {
	void save(QuoteSnapshot quote);

	QuoteSnapshot consume(QuoteConsumptionCommand command);
}
