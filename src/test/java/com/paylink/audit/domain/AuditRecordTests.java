package com.paylink.audit.domain;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;

import java.time.Instant;
import java.util.UUID;

import org.junit.jupiter.api.Test;

class AuditRecordTests {

	private static final Instant OCCURRED_AT = Instant.parse("2026-12-16T10:15:30Z");

	@Test
	void acceptsACompleteImmutableAuditRecord() {
		UUID actorId = UUID.randomUUID();
		UUID paymentId = UUID.randomUUID();
		UUID ledgerEntryId = UUID.randomUUID();

		AuditRecord record = new AuditRecord(actorId, paymentId, ledgerEntryId,
				"WALLET_CAPTURED", "Payment completed", OCCURRED_AT, "payment-123",
				"{\"status\":\"HELD\"}", "{\"status\":\"CAPTURED\"}");

		assertEquals(actorId, record.actorAccountId());
		assertEquals(paymentId, record.paymentId());
		assertEquals(ledgerEntryId, record.ledgerEntryId());
		assertEquals("WALLET_CAPTURED", record.action());
		assertEquals("Payment completed", record.reason());
		assertEquals(OCCURRED_AT, record.occurredAt());
		assertEquals("payment-123", record.operationId());
		assertEquals("{\"status\":\"HELD\"}", record.beforeState());
		assertEquals("{\"status\":\"CAPTURED\"}", record.afterState());
	}

	@Test
	void rejectsMissingActionReasonTimestampAndOperationId() {
		assertThrows(IllegalArgumentException.class, () -> new AuditRecord(null, null, null,
				null, "reason", OCCURRED_AT, "op-1", null, null));
		assertThrows(IllegalArgumentException.class, () -> new AuditRecord(null, null, null,
				"ACTION", " ", OCCURRED_AT, "op-1", null, null));
		assertThrows(NullPointerException.class, () -> new AuditRecord(null, null, null,
				"ACTION", "reason", null, "op-1", null, null));
		assertThrows(IllegalArgumentException.class, () -> new AuditRecord(null, null, null,
				"ACTION", "reason", OCCURRED_AT, " ", null, null));
	}

	@Test
	void permitsSystemActionsWithoutAnAccountActor() {
		AuditRecord record = new AuditRecord(null, null, null, "SYSTEM_RECONCILIATION",
				"Automated settlement resolution", OCCURRED_AT, "reconciliation-42", null, null);

		assertEquals("SYSTEM_RECONCILIATION", record.action());
	}

	@Test
	void rejectsValuesThatExceedThePersistedColumnLengths() {
		assertThrows(IllegalArgumentException.class, () -> new AuditRecord(null, null, null,
				"A".repeat(101), "reason", OCCURRED_AT, "op-1", null, null));
		assertThrows(IllegalArgumentException.class, () -> new AuditRecord(null, null, null,
				"ACTION", "R".repeat(1001), OCCURRED_AT, "op-1", null, null));
		assertThrows(IllegalArgumentException.class, () -> new AuditRecord(null, null, null,
				"ACTION", "reason", OCCURRED_AT, "O".repeat(201), null, null));
		assertThrows(IllegalArgumentException.class, () -> new AuditRecord(null, null, null,
				"ACTION", "reason", OCCURRED_AT, "op-1", "B".repeat(4001), null));
	}
}
