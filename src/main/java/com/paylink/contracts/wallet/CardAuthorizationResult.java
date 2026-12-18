package com.paylink.contracts.wallet;

public record CardAuthorizationResult(boolean approved, String authorizationReference) {
	public CardAuthorizationResult {
		if (approved && (authorizationReference == null || authorizationReference.isBlank())) {
			throw new IllegalArgumentException("approved authorizations require a reference");
		}
	}
}
