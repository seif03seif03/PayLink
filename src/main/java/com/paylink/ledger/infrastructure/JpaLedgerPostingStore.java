package com.paylink.ledger.infrastructure;

import java.sql.SQLException;
import java.time.Instant;
import java.util.List;
import java.util.Optional;
import java.util.UUID;

import jakarta.persistence.EntityManager;

import com.paylink.ledger.application.LedgerPostingStore;
import com.paylink.ledger.domain.LedgerEntry;
import org.springframework.jdbc.core.ConnectionCallback;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Repository;

@Repository
class JpaLedgerPostingStore implements LedgerPostingStore {
	private final LedgerPostingOperationRepository operationRepository;
	private final LedgerEntryRepository entryRepository;
	private final JdbcTemplate jdbc;
	private final EntityManager entityManager;

	JpaLedgerPostingStore(LedgerPostingOperationRepository operationRepository,
			LedgerEntryRepository entryRepository, JdbcTemplate jdbc, EntityManager entityManager) {
		this.operationRepository = operationRepository;
		this.entryRepository = entryRepository;
		this.jdbc = jdbc;
		this.entityManager = entityManager;
	}

	@Override
	public void lockOperation(String operationId) {
		jdbc.execute((ConnectionCallback<Void>) connection -> {
			String database = connection.getMetaData().getDatabaseProductName();
			String insert = "PostgreSQL".equals(database)
					? "insert into ledger_posting_lock(operation_id) values (?) on conflict (operation_id) do nothing"
					: database.startsWith("H2")
							? "merge into ledger_posting_lock(operation_id) key(operation_id) values (?)" : null;
			if (insert == null) {
				throw new SQLException("Unsupported database for ledger posting lock: " + database);
			}
			try (var statement = connection.prepareStatement(insert)) {
				statement.setString(1, operationId);
				statement.executeUpdate();
			}
			try (var statement = connection.prepareStatement(
					"select operation_id from ledger_posting_lock where operation_id=? for update")) {
				statement.setString(1, operationId);
				try (var result = statement.executeQuery()) {
					if (!result.next()) {
						throw new SQLException("Ledger operation lock was not created");
					}
				}
			}
			return null;
		});
	}

	@Override
	public Optional<String> findFingerprint(String operationId) {
		return operationRepository.findByOperationId(operationId)
				.map(LedgerPostingOperationEntity::getFingerprint);
	}

	@Override
	public Optional<LedgerEntry> findEntryById(UUID entryId) {
		return entryRepository.findByIdForUpdate(entryId).map(LedgerEntryEntity::toDomain);
	}

	@Override
	public boolean hasReversal(UUID sourceEntryId) {
		return entryRepository.findByReversalOfEntryId(sourceEntryId).isPresent();
	}

	@Override
	public void appendOperation(String operationId, String fingerprint, UUID actorAccountId,
			UUID paymentId, String reason, Instant occurredAt) {
		entityManager.persist(new LedgerPostingOperationEntity(operationId,
				fingerprint, actorAccountId, paymentId, reason, occurredAt));
		entityManager.flush();
	}

	@Override
	public void appendEntries(List<LedgerEntry> entries) {
		entries.stream().map(LedgerEntryEntity::from).forEach(entityManager::persist);
		entityManager.flush();
	}
}
