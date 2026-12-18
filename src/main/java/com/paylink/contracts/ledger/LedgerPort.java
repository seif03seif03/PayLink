package com.paylink.contracts.ledger;

/** Ledger-owned append boundary. A posting operation is atomic and idempotent by operationId. */
public interface LedgerPort {
	void post(LedgerPostingCommand command);
}
