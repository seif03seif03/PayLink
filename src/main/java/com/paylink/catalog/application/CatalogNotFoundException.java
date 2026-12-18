package com.paylink.catalog.application;

public class CatalogNotFoundException extends com.paylink.contracts.catalog.ServiceUnavailableException {

	public CatalogNotFoundException(String message) {
		super(message);
	}
}
