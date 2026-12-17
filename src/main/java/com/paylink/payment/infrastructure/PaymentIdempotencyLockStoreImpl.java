package com.paylink.payment.infrastructure;

import java.sql.Connection;
import java.sql.PreparedStatement;
import java.sql.SQLException;
import java.util.UUID;

import org.springframework.jdbc.core.ConnectionCallback;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Repository;

/** Creates account lock rows atomically on PostgreSQL and H2. */
@Repository
public class PaymentIdempotencyLockStoreImpl implements PaymentIdempotencyLockStore {
	private static final String POSTGRESQL_UPSERT = "INSERT INTO payment_idempotency_lock "
			+ "(account_id) VALUES (?) ON CONFLICT (account_id) DO NOTHING";
	private static final String H2_UPSERT = "MERGE INTO payment_idempotency_lock "
			+ "(account_id) KEY (account_id) VALUES (?)";

	private final JdbcTemplate jdbcTemplate;

	public PaymentIdempotencyLockStoreImpl(JdbcTemplate jdbcTemplate) {
		this.jdbcTemplate = jdbcTemplate;
	}

	@Override
	public int createIfAbsent(UUID accountId) {
		return jdbcTemplate.execute((ConnectionCallback<Integer>) connection ->
				insertIfAbsent(connection, accountId));
	}

	private int insertIfAbsent(Connection connection, UUID accountId) throws SQLException {
		String database = connection.getMetaData().getDatabaseProductName();
		String sql = "PostgreSQL".equals(database) ? POSTGRESQL_UPSERT
				: database.startsWith("H2") ? H2_UPSERT : null;
		if (sql == null) {
			throw new SQLException("Unsupported database for payment idempotency: " + database);
		}
		try (PreparedStatement statement = connection.prepareStatement(sql)) {
			statement.setObject(1, accountId);
			return statement.executeUpdate();
		}
	}
}
