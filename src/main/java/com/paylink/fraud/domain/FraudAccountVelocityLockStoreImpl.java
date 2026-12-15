package com.paylink.fraud.domain;

import java.sql.Connection;
import java.sql.PreparedStatement;
import java.util.UUID;

import org.springframework.jdbc.core.ConnectionCallback;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Repository;

/** Uses atomic dialect-specific upserts before acquiring a pessimistic JPA row lock. */
@Repository
public class FraudAccountVelocityLockStoreImpl implements FraudAccountVelocityLockStore {
	private static final String POSTGRESQL = "PostgreSQL";
	private static final String POSTGRESQL_UPSERT = "INSERT INTO fraud_account_velocity_lock "
			+ "(account_id) VALUES (?) ON CONFLICT (account_id) DO NOTHING";
	private static final String H2_UPSERT = "MERGE INTO fraud_account_velocity_lock "
			+ "(account_id) KEY (account_id) VALUES (?)";

	private final JdbcTemplate jdbcTemplate;

	public FraudAccountVelocityLockStoreImpl(JdbcTemplate jdbcTemplate) {
		this.jdbcTemplate = jdbcTemplate;
	}

	@Override
	public int createIfAbsent(UUID accountId) {
		return jdbcTemplate.execute((ConnectionCallback<Integer>) connection ->
				insertIfAbsent(connection, accountId));
	}

	private int insertIfAbsent(Connection connection, UUID accountId) throws java.sql.SQLException {
		String database = connection.getMetaData().getDatabaseProductName();
		String sql;
		if (POSTGRESQL.equals(database)) {
			sql = POSTGRESQL_UPSERT;
		} else if (database.startsWith("H2")) {
			sql = H2_UPSERT;
		} else {
			throw new java.sql.SQLException("Unsupported database for velocity locks: " + database);
		}
		try (PreparedStatement statement = connection.prepareStatement(sql)) {
			statement.setObject(1, accountId);
			return statement.executeUpdate();
		}
	}
}
