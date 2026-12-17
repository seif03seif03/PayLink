package com.paylink.audit.infrastructure;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.time.Instant;
import java.util.List;
import java.util.UUID;

import com.paylink.audit.application.AuditRecordFinder;
import com.paylink.audit.application.AuditRecordQuery;
import com.paylink.audit.domain.AuditRecord;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.data.jpa.test.autoconfigure.DataJpaTest;
import org.springframework.boot.jdbc.test.autoconfigure.AutoConfigureTestDatabase;
import org.springframework.context.annotation.Import;

@DataJpaTest(properties = {"spring.flyway.enabled=false",
		"spring.jpa.hibernate.ddl-auto=${audit.test.ddl:create-drop}"})
@AutoConfigureTestDatabase(replace = AutoConfigureTestDatabase.Replace.NONE)
@Import({AuditRecordFinder.class, JpaAuditRecordStore.class})
class AuditRecordFinderTests {

	private static final UUID ACTOR = UUID.randomUUID();
	private static final UUID PAYMENT = UUID.randomUUID();
	private static final Instant START = Instant.parse("2026-12-17T10:00:00Z");

	@Autowired
	private AuditRecordFinder finder;

	@Autowired
	private AuditRecordRepository repository;

	@Test
	void filtersByInclusiveStartAndExclusiveEndTime() {
		persist(record(ACTOR, PAYMENT, START, "at-start"));
		persist(record(ACTOR, PAYMENT, START.plusSeconds(60), "at-end"));

		assertEquals(List.of("at-start"), finder.find(new AuditRecordQuery(START,
				START.plusSeconds(60), null, null)).stream().map(AuditRecord::operationId).toList());
	}

	@Test
	void filtersByActorAndPaymentTogether() {
		persist(record(ACTOR, PAYMENT, START, "match"));
		persist(record(UUID.randomUUID(), PAYMENT, START, "other-actor"));
		persist(record(ACTOR, UUID.randomUUID(), START, "other-payment"));

		assertEquals(List.of("match"), finder.find(new AuditRecordQuery(null, null, ACTOR,
				PAYMENT)).stream().map(AuditRecord::operationId).toList());
	}

	@Test
	void sortsByTimeThenOperationIdAndIncludesSystemRecordsWithoutActorOrPayment() {
		persist(record(null, null, START.plusSeconds(1), "second"));
		persist(record(null, null, START, "first-b"));
		persist(record(null, null, START, "first-a"));

		List<AuditRecord> result = finder.find(new AuditRecordQuery(null, null, null, null));

		assertEquals(List.of("first-a", "first-b", "second"),
				result.stream().map(AuditRecord::operationId).toList());
		assertTrue(result.stream().allMatch(record -> record.actorAccountId() == null
				&& record.paymentId() == null));
	}

	@Test
	void returnsEmptyWhenNoRecordMatchesAndRejectsInvalidTimeRange() {
		assertEquals(List.of(), finder.find(new AuditRecordQuery(null, null, ACTOR, PAYMENT)));
		assertThrows(IllegalArgumentException.class, () -> new AuditRecordQuery(START,
				START.minusSeconds(1), null, null));
	}

	private void persist(AuditRecord record) {
		repository.saveAndFlush(AuditRecordEntity.from(record));
	}

	private AuditRecord record(UUID actor, UUID payment, Instant time, String operationId) {
		return new AuditRecord(actor, payment, null, "REVIEWED", "Review reason", time,
				operationId, null, null);
	}
}
