package com.paylink.biller.reconciliation;

public class DuplicateSettlementFileException extends RuntimeException {

	public DuplicateSettlementFileException() {
		super("The same settlement file was already processed for this biller and date");
	}
}
