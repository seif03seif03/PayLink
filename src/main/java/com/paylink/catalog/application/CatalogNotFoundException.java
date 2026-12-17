package com.paylink.catalog.application;

public class CatalogNotFoundException extends RuntimeException {

	public CatalogNotFoundException(String message) {
		super(message);
	}
}
