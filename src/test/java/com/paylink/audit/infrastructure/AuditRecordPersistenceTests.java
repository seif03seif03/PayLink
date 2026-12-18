package com.paylink.audit.infrastructure;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertThrows;

import java.lang.reflect.Field;
import java.time.Instant;
import java.util.Optional;
import java.util.UUID;

import com.paylink.audit.domain.AuditRecord;
import com.paylink.audit.application.AuditOperationConflictException;
import com.paylink.audit.application.AuditRecordWriter;
import com.paylink.contracts.audit.AuditPort;
import com.paylink.contracts.audit.AuditRecordCommand;
import org.hibernate.annotations.Immutable;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.data.jpa.test.autoconfigure.DataJpaTest;
import org.springframework.boot.jdbc.test.autoconfigure.AutoConfigureTestDatabase;
import org.springframework.boot.jpa.test.autoconfigure.TestEntityManager;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.context.annotation.Import;
import org.springframework.transaction.PlatformTransactionManager;
import org.springframework.transaction.annotation.Propagation;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.transaction.support.TransactionTemplate;

@DataJpaTest(properties = {"spring.flyway.enabled=false",
		"spring.jpa.hibernate.ddl-auto=${audit.test.ddl:create-drop}"})
@AutoConfigureTestDatabase(replace = AutoConfigureTestDatabase.Replace.NONE)
@Import({AuditRecordWriter.class, JpaAuditRecordStore.class})
class AuditRecordPersistenceTests {

	private static final AuditRecord RECORD = new AuditRecord(UUID.randomUUID(),
			UUID.randomUUID(), UUID.randomUUID(), "WALLET_CAPTURED", "Payment completed",
			Instant.parse("2026-12-16T10:15:30Z"), "payment-123",
			"{\"status\":\"HELD\"}", "{\"status\":\"CAPTURED\"}");

	@Autowired
	private TestEntityManager entityManager;

	@Autowired
	private AuditRecordRepository repository;

	@Autowired
	private AuditPort auditPort;

	@Autowired
	private PlatformTransactionManager transactionManager;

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

	@Test
	void auditPortReplayAppendsOnlyOneMatchingRecord() {
		AuditRecordCommand command = new AuditRecordCommand(UUID.randomUUID(), UUID.randomUUID(),
				"PAYMENT_CAPTURED", "Payment completed", RECORD.occurredAt(),
				"audit-port-replay");

		auditPort.record(command);
		auditPort.record(command);

		assertEquals(new AuditRecord(command.actorAccountId(), command.paymentId(), null,
				command.action(), command.reason(), command.occurredAt(), command.operationId(),
				null, null), repository.findByOperationId(command.operationId()).orElseThrow()
					.toDomain());
	}

	@Test
	void auditPortRejectsConflictingReuseOfAnOperationId() {
		AuditRecordCommand first = new AuditRecordCommand(UUID.randomUUID(), UUID.randomUUID(),
				"PAYMENT_CAPTURED", "Payment completed", RECORD.occurredAt(),
				"audit-port-conflict");
		AuditRecordCommand second = new AuditRecordCommand(first.actorAccountId(),
				first.paymentId(), first.action(), "Different reason", first.occurredAt(),
				first.operationId());

		auditPort.record(first);

		assertThrows(AuditOperationConflictException.class, () -> auditPort.record(second));
	}

	@Test
	@Transactional(propagation = Propagation.NOT_SUPPORTED)
	void exactReplayWithNanosecondTimestampIsIdempotentAfterDatabaseRoundTrip() {
		var command = new AuditRecordCommand(UUID.randomUUID(), UUID.randomUUID(), "PAYMENT_CAPTURED",
				"Payment completed", Instant.parse("2026-12-16T10:15:30.123456789Z"),
				"precision-" + UUID.randomUUID());
		auditPort.record(command);
		auditPort.record(command);
		assertEquals(Instant.parse("2026-12-16T10:15:30.123456Z"),
				repository.findByOperationId(command.operationId()).orElseThrow().toDomain().occurredAt());
	}

	@Test
	@Transactional(propagation = Propagation.NOT_SUPPORTED)
	void concurrentExactReplaysBothSucceedAndWriteOnce() throws Exception {
		var command = new AuditRecordCommand(UUID.randomUUID(), UUID.randomUUID(), "PAYMENT_CAPTURED",
				"Payment completed", Instant.parse("2026-12-16T10:15:30Z"), "concurrent-" + UUID.randomUUID());
		var start = new java.util.concurrent.CountDownLatch(1);
		try (var pool = java.util.concurrent.Executors.newFixedThreadPool(2)) {
			var first = pool.submit(() -> { start.await(); auditPort.record(command); return null; });
			var second = pool.submit(() -> { start.await(); auditPort.record(command); return null; });
			start.countDown();
			first.get(15, java.util.concurrent.TimeUnit.SECONDS);
			second.get(15, java.util.concurrent.TimeUnit.SECONDS);
		}
		assertEquals(command.operationId(), repository.findByOperationId(command.operationId()).orElseThrow()
				.toDomain().operationId());
	}

	@Test
	@Transactional(propagation = Propagation.NOT_SUPPORTED)
	void auditWriteJoinsAndRollsBackWithTheCallerTransaction() {
		AuditRecordCommand command = new AuditRecordCommand(UUID.randomUUID(), UUID.randomUUID(),
				"ACCOUNT_BLOCKED", "Support investigation", RECORD.occurredAt(),
				"audit-port-rollback");
		TransactionTemplate transaction = new TransactionTemplate(transactionManager);

		assertThrows(IllegalStateException.class, () -> transaction.execute(status -> {
			auditPort.record(command);
			throw new IllegalStateException("rollback owning operation");
		}));

		assertEquals(Optional.empty(), repository.findByOperationId(command.operationId()));
	}
}
