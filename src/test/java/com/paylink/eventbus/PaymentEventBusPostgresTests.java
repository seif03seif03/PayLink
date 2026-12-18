package com.paylink.eventbus;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;

import java.math.BigDecimal;
import java.time.Instant;
import java.util.UUID;

import com.paylink.contracts.common.Money;
import com.paylink.biller.reconciliation.ReconciliationEventInbox;
import com.paylink.contracts.payment.PaymentOutcomeEvent;
import com.paylink.contracts.payment.PaymentStatus;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.condition.EnabledIfEnvironmentVariable;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.context.ApplicationEventPublisher;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.test.context.DynamicPropertyRegistry;
import org.springframework.test.context.DynamicPropertySource;
import org.springframework.transaction.PlatformTransactionManager;
import org.springframework.transaction.support.TransactionTemplate;

@EnabledIfEnvironmentVariable(named = "PAYLINK_HARD_CASES_DB_URL", matches = ".+")
@SpringBootTest(properties = {"paylink.event-bus.enabled=true", "spring.flyway.enabled=true",
		"spring.jpa.hibernate.ddl-auto=validate", "paylink.event-bus.poll-delay=PT24H",
		"paylink.event-bus.initial-delay=PT24H",
		"paylink.execution.enabled=false", "paylink.notifications.poll-delay=PT24H"})
class PaymentEventBusPostgresTests {
	@Autowired ApplicationEventPublisher publisher;
	@Autowired PaymentEventBus bus;
	@Autowired JdbcTemplate jdbc;
	@Autowired PlatformTransactionManager manager;
	@Autowired ReconciliationEventInbox reconciliation;

	@DynamicPropertySource
	static void database(DynamicPropertyRegistry properties) {
		properties.add("spring.datasource.url", () -> System.getenv("PAYLINK_HARD_CASES_DB_URL"));
		properties.add("spring.datasource.username", () -> System.getenv("PAYLINK_HARD_CASES_DB_USER"));
		properties.add("spring.datasource.password", () -> System.getenv("PAYLINK_HARD_CASES_DB_PASSWORD"));
	}

	@Test
	void rollbackDoesNotPublishAndCommittedEventReachesBothConsumersOnce() {
		var event = event();
		var tx = new TransactionTemplate(manager);
		assertThrows(IllegalStateException.class, () -> tx.executeWithoutResult(status -> {
			publisher.publishEvent(event);
			throw new IllegalStateException("rollback");
		}));
		assertEquals(0, count("payment_event_delivery", event.eventId()));
		tx.executeWithoutResult(status -> {
			publisher.publishEvent(event);
			publisher.publishEvent(event);
		});
		assertEquals(2, count("payment_event_delivery", event.eventId()));
		bus.poll();
		bus.poll();
		assertEquals(2, jdbc.queryForObject("select count(*) from payment_event_delivery "
				+ "where event_id=? and delivered_at is not null", Integer.class, event.eventId()));
		assertEquals(1, count("reconciliation_payment_event", event.eventId()));
		assertEquals(1, reconciliation.pending("ELECTROCO").stream()
				.filter(row -> row.eventId().equals(event.eventId())).count());
		UUID batch = UUID.randomUUID();
		jdbc.update("insert into reconciliation_batch(batch_id,biller_code,business_date,file_name,file_hash,status) "
				+ "values (?,'ELECTROCO',current_date,'event-test.csv',?,'COMPLETED')", batch, batch.toString());
		jdbc.update("insert into reconciliation_line(line_id,batch_id,line_number,payment_reference,result) "
				+ "values (?,?,1,?,'SUPPORT_REVIEW')", UUID.randomUUID(), batch, event.paymentReference());
		assertEquals(1, reconciliation.pending("ELECTROCO").stream()
				.filter(row -> row.eventId().equals(event.eventId())).count());
		jdbc.update("update reconciliation_line set result='MATCHED' where batch_id=?", batch);
		assertEquals(0, reconciliation.pending("ELECTROCO").stream()
				.filter(row -> row.eventId().equals(event.eventId())).count());
		assertEquals(2, jdbc.queryForObject("select count(*) from notification where event_id=?",
				Integer.class, event.eventId()));
	}

	private int count(String table, UUID eventId) {
		return jdbc.queryForObject("select count(*) from " + table + " where event_id=?", Integer.class, eventId);
	}

	private PaymentOutcomeEvent event() {
		UUID id = UUID.randomUUID();
		return new PaymentOutcomeEvent(id, id, UUID.randomUUID(), "test-" + id, PaymentStatus.COMPLETED,
				Money.of(new BigDecimal("10.00")), Money.of(new BigDecimal("1.00")),
				Money.of(new BigDecimal("11.00")), null, Instant.now(), "ELECTROCO");
	}
}
