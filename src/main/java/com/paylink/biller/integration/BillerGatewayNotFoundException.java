package com.paylink.biller.integration;

public class BillerGatewayNotFoundException extends RuntimeException {

	public BillerGatewayNotFoundException(String billerCode) {
		super("No biller adapter is configured for code " + billerCode);
	}
}
