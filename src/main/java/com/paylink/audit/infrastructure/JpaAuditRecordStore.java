package com.paylink.audit.infrastructure;

import java.util.Optional;
import java.util.ArrayList;
import java.time.Instant;
import jakarta.persistence.EntityManager;
import jakarta.persistence.criteria.Predicate;
import java.util.List;

import com.paylink.audit.application.AuditRecordStore;
import com.paylink.audit.application.AuditRecordQuery;
import com.paylink.audit.domain.AuditRecord;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.jdbc.core.ConnectionCallback;
import org.springframework.stereotype.Repository;

@Repository
class JpaAuditRecordStore implements AuditRecordStore {

	private final AuditRecordRepository repository;
	private final JdbcTemplate jdbc;
	private final EntityManager entityManager;

	JpaAuditRecordStore(AuditRecordRepository repository, JdbcTemplate jdbc, EntityManager entityManager) {
		this.repository = repository;
		this.jdbc = jdbc;
		this.entityManager = entityManager;
	}


	@Override
	public void lockOperation(String operationId) {
		jdbc.execute((ConnectionCallback<Void>) connection -> {
			String database = connection.getMetaData().getDatabaseProductName();
			String insert = "PostgreSQL".equals(database)
					? "insert into audit_operation_lock(operation_id) values (?) on conflict (operation_id) do nothing"
					: database.startsWith("H2") ? "merge into audit_operation_lock(operation_id) key(operation_id) values (?)"
					: null;
			if (insert == null) {
				throw new java.sql.SQLException("Unsupported database for audit locking: " + database);
			}
			try (var statement = connection.prepareStatement(insert)) {
				statement.setString(1, operationId);
				statement.executeUpdate();
			}
			try (var statement = connection.prepareStatement(
					"select operation_id from audit_operation_lock where operation_id=? for update")) {
				statement.setString(1, operationId);
				try (var result = statement.executeQuery()) {
					if (!result.next()) {
						throw new java.sql.SQLException("Audit operation lock was not created");
					}
				}
			}
			return null;
		});
	}

	@Override
	public Optional<AuditRecord> findByOperationId(String operationId) {
		return repository.findByOperationId(operationId).map(AuditRecordEntity::toDomain);
	}

	@Override
	public void append(AuditRecord record) {
		repository.saveAndFlush(AuditRecordEntity.from(record));
	}

	@Override
	public List<AuditRecord> find(AuditRecordQuery query) {
		var builder = entityManager.getCriteriaBuilder();
		var criteria = builder.createQuery(AuditRecordEntity.class);
		var root = criteria.from(AuditRecordEntity.class);
		var predicates = new ArrayList<Predicate>();
		if (query.fromInclusive() != null) {
			predicates.add(builder.greaterThanOrEqualTo(root.<Instant>get("occurredAt"), query.fromInclusive()));
		}
		if (query.toExclusive() != null) {
			predicates.add(builder.lessThan(root.<Instant>get("occurredAt"), query.toExclusive()));
		}
		if (query.actorAccountId() != null) {
			predicates.add(builder.equal(root.get("actorAccountId"), query.actorAccountId()));
		}
		if (query.paymentId() != null) {
			predicates.add(builder.equal(root.get("paymentId"), query.paymentId()));
		}
		criteria.select(root).where(predicates.toArray(Predicate[]::new))
				.orderBy(builder.asc(root.get("occurredAt")), builder.asc(root.get("operationId")));
		return entityManager.createQuery(criteria).getResultList().stream().map(AuditRecordEntity::toDomain).toList();
	}
}
