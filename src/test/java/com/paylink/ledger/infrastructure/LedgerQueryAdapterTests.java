package com.paylink.ledger.infrastructure;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;

import java.math.BigDecimal;
import java.time.Instant;
import java.util.List;
import java.util.UUID;

import com.paylink.contracts.ledger.LedgerBucket;
import com.paylink.contracts.ledger.LedgerEntryType;
import com.paylink.contracts.ledger.LedgerHistoryQuery;
import com.paylink.contracts.ledger.LedgerQueryPort;
import com.paylink.ledger.domain.LedgerEntry;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.data.jpa.test.autoconfigure.DataJpaTest;
import org.springframework.boot.jpa.test.autoconfigure.TestEntityManager;
import org.springframework.context.annotation.Import;

@DataJpaTest(properties = {"spring.flyway.enabled=false", "spring.jpa.hibernate.ddl-auto=create-drop"})
@Import(LedgerQueryAdapter.class)
class LedgerQueryAdapterTests {
	private static final Instant TIME = Instant.parse("2026-12-18T12:00:00Z");

	@Autowired
	private TestEntityManager entityManager;

	@Autowired
	private LedgerEntryRepository entryRepository;

	@Autowired
	private LedgerQueryPort ledgerQueryPort;

	@Test
	void emptyWalletHasZeroAvailableAndHeldBalances() {
		UUID walletId = UUID.randomUUID();

		var balance = ledgerQueryPort.balanceOf(walletId);

		assertEquals(new BigDecimal("0.00"), balance.available().amount());
		assertEquals(new BigDecimal("0.00"), balance.held().amount());
	}

	@Test
	void derivesAvailableAndHeldBalancesFromHoldCaptureAndReleaseEntries() {
		UUID walletId = UUID.randomUUID();
		entry(walletId, LedgerBucket.AVAILABLE, "1000.00", LedgerEntryType.TOP_UP,
				"top-up", 1);
		entry(walletId, LedgerBucket.AVAILABLE, "-352.50", LedgerEntryType.HOLD,
				"hold-capture", 2);
		entry(walletId, LedgerBucket.HELD, "352.50", LedgerEntryType.HOLD,
				"hold-capture", 3);
		entry(walletId, LedgerBucket.HELD, "-352.50", LedgerEntryType.CAPTURE,
				"capture", 4);
		entry(walletId, LedgerBucket.AVAILABLE, "-100.00", LedgerEntryType.HOLD,
				"hold-release", 5);
		entry(walletId, LedgerBucket.HELD, "100.00", LedgerEntryType.HOLD,
				"hold-release", 6);
		entry(walletId, LedgerBucket.HELD, "-100.00", LedgerEntryType.RELEASE,
				"release", 7);
		entry(walletId, LedgerBucket.AVAILABLE, "100.00", LedgerEntryType.RELEASE,
				"release", 8);
		entityManager.flush();

		var balance = ledgerQueryPort.balanceOf(walletId);

		assertEquals(new BigDecimal("647.50"), balance.available().amount());
		assertEquals(new BigDecimal("0.00"), balance.held().amount());
	}

	@Test
	void rejectsAReconstructedNegativeBucketInsteadOfReportingAnInvalidBalance() {
		UUID walletId = UUID.randomUUID();
		entry(walletId, LedgerBucket.AVAILABLE, "-0.01", LedgerEntryType.HOLD,
				"bad-entry", 1);
		entityManager.flush();

		assertThrows(IllegalStateException.class, () -> ledgerQueryPort.balanceOf(walletId));
	}

	@Test
	void rejectsANegativeHeldBucketEvenWhenAvailableIsPositive() {
		UUID walletId = UUID.randomUUID();
		entry(walletId, LedgerBucket.AVAILABLE, "10.00", LedgerEntryType.TOP_UP, "fund", 1);
		entry(walletId, LedgerBucket.HELD, "-1.00", LedgerEntryType.CAPTURE, "bad-held", 2);
		entityManager.flush();
		assertThrows(IllegalStateException.class, () -> ledgerQueryPort.balanceOf(walletId));
	}

	@Test
	void pagesNewestEntriesInStableTimestampAndIdOrder() {
		UUID walletId = UUID.randomUUID();
		UUID first = UUID.fromString("00000000-0000-0000-0000-000000000001");
		UUID second = UUID.fromString("00000000-0000-0000-0000-000000000002");
		UUID third = UUID.fromString("00000000-0000-0000-0000-000000000003");
		entry(walletId, first, "1.00", "history-1");
		entry(walletId, second, "2.00", "history-2");
		entry(walletId, third, "3.00", "history-3");
		entityManager.flush();

		var firstPage = ledgerQueryPort.history(new LedgerHistoryQuery(walletId, 0, 2));
		var secondPage = ledgerQueryPort.history(new LedgerHistoryQuery(walletId, 1, 2));

		assertEquals(List.of(third, second), firstPage.entries().stream()
				.map(entry -> entry.id()).toList());
		assertEquals(List.of(first), secondPage.entries().stream()
				.map(entry -> entry.id()).toList());
		assertEquals(3, firstPage.totalEntries());
	}

	@Test
	void unknownWalletReturnsEmptyHistoryAndZeroBalance() {
		UUID walletId = UUID.randomUUID();

		assertEquals(0, ledgerQueryPort.history(new LedgerHistoryQuery(walletId, 0, 10))
				.totalEntries());
		assertEquals(new BigDecimal("0.00"), ledgerQueryPort.balanceOf(walletId).available().amount());
	}

	private void entry(UUID walletId, LedgerBucket bucket, String amount, LedgerEntryType type,
			String operationId, int sequence) {
		LedgerEntry ledgerEntry = new LedgerEntry(UUID.randomUUID(), walletId, null, UUID.randomUUID(),
				bucket, new BigDecimal(amount), type, TIME.plusSeconds(sequence), operationId);
		entryRepository.save(LedgerEntryEntity.from(ledgerEntry));
	}

	private void entry(UUID walletId, UUID id, String amount, String operationId) {
		LedgerEntry ledgerEntry = new LedgerEntry(id, walletId, null, null, LedgerBucket.AVAILABLE,
				new BigDecimal(amount), LedgerEntryType.TOP_UP, TIME, operationId);
		entryRepository.save(LedgerEntryEntity.from(ledgerEntry));
	}
}
