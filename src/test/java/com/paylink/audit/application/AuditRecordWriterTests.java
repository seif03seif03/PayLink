package com.paylink.audit.application;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;

import java.time.Instant;
import java.util.Optional;
import java.util.UUID;

import com.paylink.audit.domain.AuditRecord;
import com.paylink.contracts.audit.AuditRecordCommand;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

class AuditRecordWriterTests {

	private static final Instant OCCURRED_AT = Instant.parse("2026-12-17T10:15:30Z");
	private static final String OPERATION_ID = "payment-operation-123";
	private AuditRecordStore store;
	private AuditRecordWriter writer;
	private AuditRecordCommand command;

	@BeforeEach
	void setUp() {
		store = mock(AuditRecordStore.class);
		writer = new AuditRecordWriter(store);
		command = new AuditRecordCommand(UUID.randomUUID(), UUID.randomUUID(),
				"PAYMENT_CAPTURED", "Payment completed", OCCURRED_AT, OPERATION_ID);
	}

	@Test
	void appendsAFirstAuditCommand() {
		when(store.findByOperationId(OPERATION_ID)).thenReturn(Optional.empty());

		writer.record(command);

		verify(store).append(new AuditRecord(command.actorAccountId(), command.paymentId(), null,
				command.action(), command.reason(), OCCURRED_AT, OPERATION_ID, null, null));
	}

	@Test
	void treatsAnExactOperationReplayAsSuccessfulWithoutAppendingAgain() {
		AuditRecord existing = toDomain(command);
		when(store.findByOperationId(OPERATION_ID)).thenReturn(Optional.of(existing));

		writer.record(command);

		verify(store, never()).append(existing);
	}

	@Test
	void rejectsReuseOfAnOperationIdWithDifferentAuditData() {
		AuditRecord existing = toDomain(command);
		AuditRecordCommand conflicting = new AuditRecordCommand(command.actorAccountId(),
				command.paymentId(), command.action(), "Different reason", OCCURRED_AT,
				OPERATION_ID);
		when(store.findByOperationId(OPERATION_ID)).thenReturn(Optional.of(existing));

		assertThrows(AuditOperationConflictException.class, () -> writer.record(conflicting));
		verify(store, never()).append(existing);
	}

	@Test
	void rejectsInvalidCommandsBeforeCallingPersistence() {
		AuditRecordCommand invalid = new AuditRecordCommand(command.actorAccountId(),
				command.paymentId(), command.action(), " ", OCCURRED_AT, OPERATION_ID);

		assertThrows(IllegalArgumentException.class, () -> writer.record(invalid));
		verifyNoInteractions(store);
	}

	@Test
	void propagatesPersistenceFailuresToTheTransactionOwner() {
		IllegalStateException failure = new IllegalStateException("database unavailable");
		when(store.findByOperationId(OPERATION_ID)).thenThrow(failure);

		assertEquals(failure, assertThrows(IllegalStateException.class,
				() -> writer.record(command)));
	}

	private AuditRecord toDomain(AuditRecordCommand auditCommand) {
		return new AuditRecord(auditCommand.actorAccountId(), auditCommand.paymentId(), null,
				auditCommand.action(), auditCommand.reason(), auditCommand.occurredAt(),
				auditCommand.operationId(), null, null);
	}
}
