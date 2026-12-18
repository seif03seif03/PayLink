package com.paylink.ledger.application;

public class LedgerPostingConflictException extends RuntimeException {
	private static final long serialVersionUID = 1L;

	public LedgerPostingConflictException(String operationId) {
		super("Ledger operation ID was reused with different entries: " + operationId);
	}
}
