package com.paylink.ledger.infrastructure;

import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertThrows;

import java.math.BigDecimal;
import java.time.Clock;
import java.util.List;
import java.util.UUID;

import com.paylink.contracts.audit.AuditPort;
import com.paylink.contracts.ledger.LedgerBucket;
import com.paylink.contracts.ledger.LedgerEntryPosting;
import com.paylink.contracts.ledger.LedgerEntryType;
import com.paylink.contracts.ledger.LedgerPort;
import com.paylink.contracts.ledger.LedgerPostingCommand;
import com.paylink.ledger.application.LedgerPostingService;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.data.jpa.test.autoconfigure.DataJpaTest;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Import;
import org.springframework.context.annotation.Primary;
import org.springframework.boot.test.context.TestConfiguration;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.transaction.annotation.Propagation;
import org.springframework.transaction.annotation.Transactional;

@DataJpaTest(properties = {"spring.flyway.enabled=false", "spring.jpa.hibernate.ddl-auto=create-drop"})
@Import({JpaLedgerPostingStore.class, LedgerPostingService.class,
		LedgerPostingTransactionTests.AuditFailureConfiguration.class})
class LedgerPostingTransactionTests {
	@Autowired
	private LedgerPort ledgerPort;

	@Autowired
	private LedgerEntryRepository entryRepository;

	@Autowired
	private LedgerPostingOperationRepository operationRepository;

	@Autowired
	private JdbcTemplate jdbc;

	@Test
	@Transactional(propagation = Propagation.NOT_SUPPORTED)
	void auditFailureRollsBackTheOperationAndEveryLedgerEntry() {
		String operationId = "audit-failure-" + UUID.randomUUID();
		LedgerPostingCommand command = command(operationId);

		assertThrows(IllegalStateException.class, () -> ledgerPort.post(command));

		assertFalse(operationRepository.existsById(operationId));
		assertFalse(entryRepository.findAll().stream()
				.anyMatch(entry -> entry.getOperationId().equals(operationId)));
		assertFalse(lockExists(operationId));
	}

	private boolean lockExists(String operationId) {
		Integer count = jdbc.queryForObject("select count(*) from ledger_posting_lock where operation_id = ?",
				Integer.class, operationId);
		return count != null && count > 0;
	}

	private LedgerPostingCommand command(String operationId) {
		return new LedgerPostingCommand(null, null, operationId, "Test audit rollback",
				List.of(new LedgerEntryPosting(UUID.randomUUID(), null, LedgerBucket.AVAILABLE,
						new BigDecimal("14.25"), LedgerEntryType.TOP_UP)));
	}

	@TestConfiguration
	static class AuditFailureConfiguration {
		@Bean
		@Primary
		AuditPort auditPort() {
			return command -> { throw new IllegalStateException("audit unavailable"); };
		}

		@Bean
		@Primary
		Clock clock() {
			return Clock.systemUTC();
		}
	}
}
