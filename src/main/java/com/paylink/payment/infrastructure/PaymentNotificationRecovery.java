package com.paylink.payment.infrastructure;

import java.sql.Timestamp;
import java.time.Duration;
import java.time.Instant;
import java.util.List;
import java.util.UUID;

import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Repository;
import org.springframework.transaction.annotation.Transactional;

import com.paylink.contracts.common.Money;
import com.paylink.contracts.payment.PaymentOutcomeEvent;
import com.paylink.contracts.payment.PaymentStatus;
import com.paylink.contracts.payment.PendingPaymentNotifications;

/** Reconstruct missed events from immutable settlement history without replaying wallet work. */
@Repository
public class PaymentNotificationRecovery implements PendingPaymentNotifications {
	static final Duration RETRY_DELAY = Duration.ofMinutes(1);
	private final JdbcTemplate db;

	public PaymentNotificationRecovery(JdbcTemplate db) {
		this.db = db;
	}

	@Override
	@Transactional
	public List<PaymentOutcomeEvent> claimDue(Instant now) {
		// A refunded payment has a FAILED history entry with the original customer-facing reason.
		var due = db.query("""
				select e.payment_id, e.account_id, e.payment_reference, e.biller_code,
				       e.bill_amount, e.fee_amount, h.status, h.reason, h.changed_at
				from payment_execution e join payment_execution_history h
				  on h.payment_id = e.payment_id and h.status = e.decision
				where e.notification_due_at <= ?
				order by e.notification_due_at, e.payment_id limit 100
				for update skip locked
				""", (rs, row) -> {
					var id = rs.getObject("payment_id", UUID.class);
					var bill = Money.of(rs.getBigDecimal("bill_amount"));
					var fee = Money.of(rs.getBigDecimal("fee_amount"));
					return new PaymentOutcomeEvent(id, id, rs.getObject("account_id", UUID.class),
							rs.getString("payment_reference"), PaymentStatus.valueOf(rs.getString("status")),
							bill, fee, Money.of(bill.amount().add(fee.amount())), rs.getString("reason"),
							rs.getTimestamp("changed_at").toInstant(), rs.getString("biller_code"));
				}, Timestamp.from(now));
		if (!due.isEmpty()) {
			db.batchUpdate("update payment_execution set notification_due_at=? where payment_id=?",
					due, due.size(), (statement, event) -> {
						statement.setTimestamp(1, Timestamp.from(now.plus(RETRY_DELAY)));
						statement.setObject(2, event.paymentId());
					});
		}
		return due;
	}

	@Override
	public void markQueued(UUID eventId) {
		db.update("update payment_execution set notification_due_at=null "
				+ "where payment_id=? and notification_due_at is not null", eventId);
	}
}
