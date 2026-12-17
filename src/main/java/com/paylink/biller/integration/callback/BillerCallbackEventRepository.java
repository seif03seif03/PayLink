package com.paylink.biller.integration.callback;

import java.math.BigDecimal;
import java.time.Instant;
import java.sql.Timestamp;

import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Repository;

@Repository
public class BillerCallbackEventRepository {

	private final JdbcTemplate jdbcTemplate;

	public BillerCallbackEventRepository(JdbcTemplate jdbcTemplate) {
		this.jdbcTemplate = jdbcTemplate;
	}

	public boolean insertIfAbsent(
			String eventId,
			String paymentReference,
			String status,
			BigDecimal amount,
			Instant receivedAt) {
		int inserted = jdbcTemplate.update(
				"""
				INSERT INTO callback_event (
					provider_event_id, payment_reference, result_status, biller_amount,
					signature_valid, received_at
				) VALUES (?, ?, ?, ?, TRUE, ?)
				ON CONFLICT (provider_event_id) DO NOTHING
				""",
				eventId,
				paymentReference,
				status,
				amount,
				Timestamp.from(receivedAt));
		return inserted == 1;
	}
}
