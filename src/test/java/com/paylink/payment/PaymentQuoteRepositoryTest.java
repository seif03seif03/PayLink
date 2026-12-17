package com.paylink.payment;

import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.time.Instant;
import java.util.UUID;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.jdbc.datasource.DriverManagerDataSource;

class PaymentQuoteRepositoryTest {

	private static final Instant NOW = Instant.parse("2026-12-16T12:00:00Z");

	private final JdbcTemplate jdbc = new JdbcTemplate(new DriverManagerDataSource(
			"jdbc:h2:mem:quote-consumption;MODE=PostgreSQL;DB_CLOSE_DELAY=-1", "sa", ""));
	private PaymentQuoteRepository quoteRepository;

	@BeforeEach
	void setUp() {
		quoteRepository = new PaymentQuoteRepository(jdbc);
		createQuoteTable();
	}

	void createQuoteTable() {
		jdbc.execute("DROP TABLE IF EXISTS payment_quote");
		jdbc.execute("""
				CREATE TABLE payment_quote (
					quote_id UUID PRIMARY KEY,
					owner_id VARCHAR(255) NOT NULL,
					expires_at TIMESTAMP WITH TIME ZONE NOT NULL,
					consumed_at TIMESTAMP WITH TIME ZONE
				)
				""");
	}

	@Test
	void onlyOneConfirmationCanConsumeAQuote() {
		UUID quoteId = insertQuote("customer-1", NOW.plusSeconds(60));

		assertTrue(quoteRepository.consume(quoteId, "customer-1", NOW));
		assertFalse(quoteRepository.consume(quoteId, "customer-1", NOW));
	}

	@Test
	void expiredOrAnotherCustomersQuoteCannotBeConsumed() {
		UUID expiredQuoteId = insertQuote("customer-1", NOW);
		UUID otherCustomersQuoteId = insertQuote("customer-2", NOW.plusSeconds(60));

		assertFalse(quoteRepository.consume(expiredQuoteId, "customer-1", NOW));
		assertFalse(quoteRepository.consume(otherCustomersQuoteId, "customer-1", NOW));
	}

	private UUID insertQuote(String ownerId, Instant expiresAt) {
		UUID quoteId = UUID.randomUUID();
		jdbc.update("INSERT INTO payment_quote (quote_id, owner_id, expires_at) VALUES (?, ?, ?)",
				quoteId, ownerId, java.sql.Timestamp.from(expiresAt));
		return quoteId;
	}
}
