package com.paylink.eventbus;

import java.sql.ResultSet;
import java.sql.SQLException;
import java.time.Instant;
import java.util.List;
import java.util.UUID;

import com.paylink.contracts.common.Money;
import com.paylink.biller.reconciliation.ReconciliationEventInbox;
import com.paylink.contracts.payment.PaymentOutcomeEvent;
import com.paylink.contracts.payment.PaymentStatus;
import com.paylink.notification.application.NotificationListener;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.context.event.EventListener;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;
import org.springframework.transaction.PlatformTransactionManager;
import org.springframework.transaction.annotation.Propagation;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.transaction.support.TransactionTemplate;

/** PostgreSQL-backed transactional event bus with independent durable subscribers. */
@Component
@ConditionalOnProperty(name = "paylink.event-bus.enabled", havingValue = "true")
public class PaymentEventBus {
	private static final Logger LOG = LoggerFactory.getLogger(PaymentEventBus.class);
	private static final List<String> CONSUMERS = List.of("NOTIFICATION", "RECONCILIATION");
	private final JdbcTemplate jdbc;
	private final NotificationListener notifications;
	private final ReconciliationEventInbox reconciliation;
	private final TransactionTemplate transaction;

	public PaymentEventBus(JdbcTemplate jdbc, NotificationListener notifications, ReconciliationEventInbox reconciliation,
			PlatformTransactionManager manager) {
		this.jdbc = jdbc;
		this.notifications = notifications;
		this.reconciliation = reconciliation;
		this.transaction = new TransactionTemplate(manager);
	}

	/** The event and both deliveries commit atomically with payment settlement. */
	@EventListener
	@Transactional(propagation = Propagation.MANDATORY)
	public void publish(PaymentOutcomeEvent event) {
		for (String consumer : CONSUMERS) {
			jdbc.update("insert into payment_event_delivery (event_id, consumer, payment_id, account_id, "
					+ "payment_reference, status, bill_amount, fee_amount, total_amount, reason, occurred_at, biller_code) "
					+ "values (?,?,?,?,?,?,?,?,?,?,?,?) on conflict (event_id, consumer) do nothing",
					event.eventId(), consumer, event.paymentId(), event.accountId(), event.paymentReference(),
					event.status().name(), event.billAmount().amount(), event.feeAmount().amount(),
					event.totalAmount().amount(), event.reason(), java.sql.Timestamp.from(event.occurredAt()),
					event.billerCode());
		}
	}

	@Scheduled(fixedDelayString = "${paylink.event-bus.poll-delay:PT1S}",
			initialDelayString = "${paylink.event-bus.initial-delay:PT1S}")
	public void poll() {
		for (String consumer : CONSUMERS) {
			try {
				transaction.executeWithoutResult(status -> consumeOne(consumer));
			} catch (RuntimeException error) {
				LOG.error("Event delivery failed for {}; will retry", consumer, error);
			}
		}
	}

	private void consumeOne(String consumer) {
		var rows = jdbc.query("select * from payment_event_delivery where consumer=? and delivered_at is null "
				+ "order by occurred_at, event_id limit 1 for update skip locked", this::readEvent, consumer);
		if (rows.isEmpty()) {
			return;
		}
		PaymentOutcomeEvent event = rows.getFirst();
		if ("NOTIFICATION".equals(consumer)) {
			notifications.consumeOutcome(event);
		} else {
			reconciliation.record(event);
		}
		jdbc.update("update payment_event_delivery set delivered_at=current_timestamp where event_id=? and consumer=?",
				event.eventId(), consumer);
	}

	private PaymentOutcomeEvent readEvent(ResultSet row, int index) throws SQLException {
		Instant occurred = row.getTimestamp("occurred_at").toInstant();
		return new PaymentOutcomeEvent(row.getObject("event_id", UUID.class), row.getObject("payment_id", UUID.class),
				row.getObject("account_id", UUID.class), row.getString("payment_reference"),
				PaymentStatus.valueOf(row.getString("status")), Money.of(row.getBigDecimal("bill_amount")),
				Money.of(row.getBigDecimal("fee_amount")), Money.of(row.getBigDecimal("total_amount")),
				row.getString("reason"), occurred, row.getString("biller_code"));
	}
}
