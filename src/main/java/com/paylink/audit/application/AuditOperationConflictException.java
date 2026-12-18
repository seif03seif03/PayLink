package com.paylink.audit.application;

public class AuditOperationConflictException extends IllegalStateException {

	private static final long serialVersionUID = 1L;

	public AuditOperationConflictException(String operationId) {
		super("operation ID is already associated with different audit data: " + operationId);
	}
}
