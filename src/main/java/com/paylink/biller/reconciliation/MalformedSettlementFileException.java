package com.paylink.biller.reconciliation;

public class MalformedSettlementFileException extends RuntimeException {

	public MalformedSettlementFileException(String message) {
		super(message);
	}

	public MalformedSettlementFileException(String message, Throwable cause) {
		super(message, cause);
	}
}
