package com.paylink.biller.reconciliation;

import com.paylink.contracts.payment.PaymentOutcomeEvent;
import java.math.BigDecimal;
import java.time.Instant;
import java.util.List;
import java.util.UUID;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Service;

/** Owns the reconciliation module's durable projection of terminal payment events. */
@Service
@ConditionalOnProperty(name = "paylink.event-bus.enabled", havingValue = "true")
public class ReconciliationEventInbox {
	private final JdbcTemplate jdbc;

	public ReconciliationEventInbox(JdbcTemplate jdbc) {
		this.jdbc = jdbc;
	}

	public void record(PaymentOutcomeEvent event) {
		jdbc.update("insert into reconciliation_payment_event (event_id, payment_id, payment_reference, "
				+ "biller_code, status, bill_amount, occurred_at) values (?,?,?,?,?,?,?) "
				+ "on conflict (event_id) do nothing", event.eventId(), event.paymentId(),
				event.paymentReference(), event.billerCode(), event.status().name(),
				event.billAmount().amount(), java.sql.Timestamp.from(event.occurredAt()));
	}

	/** Pending projection rows whose payment has not appeared in a settlement report. */
	public List<PendingSettlement> pending(String biller) {
		return jdbc.query("select e.event_id, e.payment_reference, e.status, e.bill_amount, e.occurred_at "
				+ "from reconciliation_payment_event e where e.biller_code=? and not exists "
				+ "(select 1 from reconciliation_line l join reconciliation_batch b on b.batch_id=l.batch_id "
				+ "where l.payment_reference=e.payment_reference and b.biller_code=e.biller_code "
				+ "and l.result <> 'SUPPORT_REVIEW') "
				+ "order by e.occurred_at, e.event_id limit 100", (row, index) -> new PendingSettlement(
						row.getObject("event_id", UUID.class), row.getString("payment_reference"),
						row.getString("status"), row.getBigDecimal("bill_amount"),
						row.getTimestamp("occurred_at").toInstant()), biller);
	}

	public record PendingSettlement(UUID eventId, String paymentReference, String status,
			BigDecimal billAmount, Instant occurredAt) {
	}
}
