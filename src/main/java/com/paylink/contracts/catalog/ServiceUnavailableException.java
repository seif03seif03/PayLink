package com.paylink.contracts.catalog;

/** The requested catalog service is absent or unavailable for new payments. */
public class ServiceUnavailableException extends RuntimeException {
	public ServiceUnavailableException(String message) {
		super(message);
	}
}
