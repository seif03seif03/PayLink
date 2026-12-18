package com.paylink.contracts.fraud;

public record FraudDecision(boolean approved, String reason) {
	public static FraudDecision allow() {
		return new FraudDecision(true, null);
	}

	public static FraudDecision deny(String reason) {
		return new FraudDecision(false, reason);
	}
}
