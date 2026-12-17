package com.paylink.audit.infrastructure;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertThrows;

import java.lang.reflect.Field;
import java.time.Instant;
import java.util.UUID;

import com.paylink.audit.domain.AuditRecord;
import org.hibernate.annotations.Immutable;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.data.jpa.test.autoconfigure.DataJpaTest;
import org.springframework.boot.jpa.test.autoconfigure.TestEntityManager;
import org.springframework.dao.DataIntegrityViolationException;

@DataJpaTest(properties = {"spring.flyway.enabled=false",
		"spring.jpa.hibernate.ddl-auto=create-drop"})
class AuditRecordPersistenceTests {

	private static final AuditRecord RECORD = new AuditRecord(UUID.randomUUID(),
			UUID.randomUUID(), UUID.randomUUID(), "WALLET_CAPTURED", "Payment completed",
			Instant.parse("2026-12-16T10:15:30Z"), "payment-123",
			"{\"status\":\"HELD\"}", "{\"status\":\"CAPTURED\"}");

	@Autowired
	private TestEntityManager entityManager;

	@Autowired
	private AuditRecordRepository repository;

	@Test
	void persistsAllAuditFieldsAndFindsRecordByOperationId() {
		AuditRecordEntity stored = repository.saveAndFlush(AuditRecordEntity.from(RECORD));
		entityManager.clear();

		AuditRecordEntity found = repository.findByOperationId("payment-123").orElseThrow();
		assertNotNull(found.getId());
		assertEquals(RECORD, found.toDomain());
		assertEquals(stored.getId(), found.getId());
	}

	@Test
	void rejectsASecondRecordForTheSameOperation() {
		repository.saveAndFlush(AuditRecordEntity.from(RECORD));
		AuditRecord duplicate = new AuditRecord(RECORD.actorAccountId(), RECORD.paymentId(),
				RECORD.ledgerEntryId(), "WALLET_CAPTURED", "Duplicate attempt",
				RECORD.occurredAt(), RECORD.operationId(), null, null);

		assertThrows(DataIntegrityViolationException.class,
				() -> repository.saveAndFlush(AuditRecordEntity.from(duplicate)));
	}

	@Test
	void ignoresEntityMutationBecauseAuditRowsAreImmutable() throws Exception {
		AuditRecordEntity stored = repository.saveAndFlush(AuditRecordEntity.from(RECORD));
		Field reasonField = AuditRecordEntity.class.getDeclaredField("reason");
		reasonField.setAccessible(true);
		reasonField.set(stored, "Changed reason");
		entityManager.flush();
		entityManager.clear();

		assertEquals("Payment completed", repository.findById(stored.getId())
				.orElseThrow().getReason());
		assertNotNull(AuditRecordEntity.class.getAnnotation(Immutable.class));
	}
}
