package com.paylink.account.api;

import java.util.UUID;

import org.springframework.security.oauth2.jwt.Jwt;

final class AccountJwtIdentity {
	private AccountJwtIdentity() {
	}

	static UUID accountId(Jwt jwt) {
		if (jwt == null) {
			throw new IllegalArgumentException("authenticated account is required");
		}
		try {
			return UUID.fromString(jwt.getSubject());
		} catch (IllegalArgumentException exception) {
			throw new IllegalArgumentException("JWT subject must be an account UUID", exception);
		}
	}
}
