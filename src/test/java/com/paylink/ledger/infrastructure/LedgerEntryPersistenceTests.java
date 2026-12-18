package com.paylink.ledger.infrastructure;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertThrows;

import java.lang.reflect.Field;
import java.math.BigDecimal;
import java.time.Instant;
import java.util.UUID;

import com.paylink.contracts.ledger.LedgerBucket;
import com.paylink.ledger.domain.LedgerEntry;
import com.paylink.contracts.ledger.LedgerEntryType;
import org.hibernate.annotations.Immutable;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.data.jpa.test.autoconfigure.DataJpaTest;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.boot.jpa.test.autoconfigure.TestEntityManager;

@DataJpaTest(properties = {"spring.flyway.enabled=false", "spring.jpa.hibernate.ddl-auto=create-drop"})
class LedgerEntryPersistenceTests {
	@Autowired
	private TestEntityManager entityManager;

	@Autowired
	private LedgerEntryRepository repository;

	@Test
	void persistsEveryFieldAndMapsSignedAmountsBackToTheDomain() {
		LedgerEntry expected = entry(new BigDecimal("-42.35"));

		repository.saveAndFlush(LedgerEntryEntity.from(expected));
		entityManager.clear();

		assertEquals(expected, repository.findById(expected.id()).orElseThrow().toDomain());
	}

	@Test
	void preventsDuplicateOperationWalletBucketAndTypeEntries() {
		LedgerEntry first = entry(new BigDecimal("10.00"));
		LedgerEntry duplicate = new LedgerEntry(UUID.randomUUID(), first.walletId(), first.paymentId(),
				first.holdId(), first.bucket(), new BigDecimal("-10.00"), first.type(),
				first.createdAt(), first.operationId());
		repository.saveAndFlush(LedgerEntryEntity.from(first));

		assertThrows(DataIntegrityViolationException.class,
				() -> repository.saveAndFlush(LedgerEntryEntity.from(duplicate)));
	}

	@Test
	void ignoresEntityMutationBecauseLedgerEntriesAreImmutable() throws Exception {
		LedgerEntryEntity stored = repository.saveAndFlush(LedgerEntryEntity.from(entry(
				new BigDecimal("10.00"))));
		Field amountField = LedgerEntryEntity.class.getDeclaredField("signedAmount");
		amountField.setAccessible(true);
		amountField.set(stored, new BigDecimal("99.00"));
		entityManager.flush();
		entityManager.clear();

		assertEquals(new BigDecimal("10.00"), repository.findById(stored.getId()).orElseThrow()
				.getSignedAmount());
		assertNotNull(LedgerEntryEntity.class.getAnnotation(Immutable.class));
	}

	private LedgerEntry entry(BigDecimal amount) {
		return new LedgerEntry(UUID.randomUUID(), UUID.randomUUID(), UUID.randomUUID(), null,
				LedgerBucket.AVAILABLE, amount, LedgerEntryType.TOP_UP,
				Instant.parse("2026-12-18T12:00:00Z"), "top-up-" + UUID.randomUUID());
	}
}
