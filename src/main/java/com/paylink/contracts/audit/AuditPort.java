package com.paylink.contracts.audit;

/** Owned and implemented by Audit. operationId makes repeated writes safe. */
public interface AuditPort {
	void record(AuditRecordCommand command);
}
