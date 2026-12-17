package com.paylink.payment;

import java.sql.Timestamp;
import java.time.Instant;
import java.util.UUID;

import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Repository;

@Repository
public class PaymentQuoteRepository {

	private final JdbcTemplate jdbc;

	public PaymentQuoteRepository(JdbcTemplate jdbc) {
		this.jdbc = jdbc;
	}

	public boolean consume(UUID quoteId, String ownerId, Instant now) {
		return jdbc.update("""
				UPDATE payment_quote
				SET consumed_at = ?
				WHERE quote_id = ? AND owner_id = ? AND consumed_at IS NULL AND expires_at > ?
				""", Timestamp.from(now), quoteId, ownerId, Timestamp.from(now)) == 1;
	}
}
