package com.paylink.payment.domain;

import java.sql.Connection;
import java.sql.PreparedStatement;
import java.sql.SQLException;
import java.util.UUID;

import org.springframework.jdbc.core.ConnectionCallback;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Repository;

/** Inserts one durable mutex row using the database's atomic conflict operation. */
@Repository
public class DailyPaymentLimitLockStoreImpl implements DailyPaymentLimitLockStore {
	private static final String POSTGRESQL_UPSERT = "INSERT INTO daily_payment_limit_lock "
			+ "(account_id) VALUES (?) ON CONFLICT (account_id) DO NOTHING";
	private static final String H2_UPSERT = "MERGE INTO daily_payment_limit_lock "
			+ "(account_id) KEY (account_id) VALUES (?)";

	private final JdbcTemplate jdbcTemplate;

	public DailyPaymentLimitLockStoreImpl(JdbcTemplate jdbcTemplate) {
		this.jdbcTemplate = jdbcTemplate;
	}

	@Override
	public int createIfAbsent(UUID accountId) {
		return jdbcTemplate.execute((ConnectionCallback<Integer>) connection ->
				insertIfAbsent(connection, accountId));
	}

	private int insertIfAbsent(Connection connection, UUID accountId) throws SQLException {
		String database = connection.getMetaData().getDatabaseProductName();
		String sql;
		if ("PostgreSQL".equals(database)) {
			sql = POSTGRESQL_UPSERT;
		} else if (database.startsWith("H2")) {
			sql = H2_UPSERT;
		} else {
			throw new SQLException("Unsupported database for daily payment limits: " + database);
		}
		try (PreparedStatement statement = connection.prepareStatement(sql)) {
			statement.setObject(1, accountId);
			return statement.executeUpdate();
		}
	}
}
