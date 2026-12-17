package com.paylink.contracts.audit;

/** Audit boundary consumed by other PayLink modules. */
public interface AuditPort {
	void record(AuditRecordCommand command);
}
