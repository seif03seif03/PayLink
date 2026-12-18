package com.paylink.ledger.application;

public class InvalidLedgerReversalException extends IllegalArgumentException {
	private static final long serialVersionUID = 1L;

	public InvalidLedgerReversalException(String message) {
		super(message);
	}
}
