package com.paylink.contracts.fraud;

/** Fraud records and evaluates only first-seen payment attempts. */
public interface FraudCheckPort {
	FraudDecision checkNewAttempt(FraudCheckRequest request);
}
