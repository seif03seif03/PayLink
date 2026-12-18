package com.paylink.fees.domain;

import java.util.UUID;

/** Raised when a service has no effective fee rule at the quote time. */
public class FeeRuleNotFoundException extends RuntimeException {
	private static final long serialVersionUID = 1L;

	public FeeRuleNotFoundException(UUID serviceId) {
		super("No active fee rule is configured for service " + serviceId);
	}
}
