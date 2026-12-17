package com.paylink.biller.reconciliation;

import java.util.UUID;

public class ReconciliationNotFoundException extends RuntimeException {

	public ReconciliationNotFoundException(UUID batchId) {
		super("Reconciliation batch was not found: " + batchId);
	}
}
