package com.paylink.payment.infrastructure;

import java.sql.Timestamp;
import java.time.Clock;
import java.time.Instant;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.UUID;

import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Repository;
import org.springframework.transaction.annotation.Propagation;
import org.springframework.transaction.annotation.Transactional;

import com.paylink.contracts.audit.AuditPort;
import com.paylink.contracts.audit.AuditRecordCommand;
import com.paylink.contracts.biller.PaymentSubmission;
import com.paylink.contracts.biller.ProviderOutcomeType;
import com.paylink.contracts.common.Money;
import com.paylink.contracts.payment.PaymentStatus;
import com.paylink.contracts.payment.QuoteSnapshot;
import com.paylink.payment.application.PaymentFundingCommand;
import com.paylink.payment.application.PaymentInitiationResult;
import com.paylink.payment.application.PaymentReadRepository;
import com.paylink.payment.application.PaymentSubmissionQueue;
import com.paylink.payment.domain.Payment;
import com.paylink.payment.domain.PaymentStateMachine;

@Repository
public class PaymentExecutionStore implements PaymentSubmissionQueue, PaymentReadRepository {
	private final JdbcTemplate db;
	private final Clock clock;
	private final AuditPort audit;

	public PaymentExecutionStore(JdbcTemplate db, Clock clock, AuditPort audit) {
		this.db = db;
		this.clock = clock;
		this.audit = audit;
	}

	public record Job(PaymentFundingCommand funds, String reference, UUID serviceId, String biller,
			PaymentStatus status, Instant due, Instant unknownAt, int queries,
			ProviderOutcomeType decision, String reason) {
		public UUID id() {
			return funds.paymentId();
		}
	}

	@Override
	@Transactional(propagation = Propagation.MANDATORY)
	public void prepare(UUID paymentId, QuoteSnapshot quote) {
		db.update("""
				insert into payment_execution(payment_id,payment_reference,account_id,agent_id,
				service_id,biller_code,bill_amount,fee_amount,status,due_at)
				values (?,?,?,?,?,?,?,?,'INITIATED',null)
				""", paymentId, "PAY-" + paymentId, quote.accountId(), quote.agentAccountId(),
				quote.serviceId(), quote.billerCode(), quote.billAmount().amount(), quote.feeAmount().amount());
	}

	@Override
	@Transactional(propagation = Propagation.MANDATORY)
	public void discard(UUID paymentId) {
		if (db.update("delete from payment_execution where payment_id=? and status='INITIATED'", paymentId) != 1) {
			throw new IllegalStateException("Could not discard the unfunded payment");
		}
	}

	@Override
	@Transactional(propagation = Propagation.MANDATORY)
	public void enqueue(PaymentInitiationResult held, QuoteSnapshot quote, Map<String, String> inputs) {
		if (held.status() != PaymentStatus.FUNDS_HELD) {
			throw new IllegalArgumentException("A submission requires held funds");
		}
		inputs.forEach((key, value) -> db.update("insert into payment_submission_input values (?,?,?)",
				held.paymentId(), key, value));
		transition(held.paymentId(), PaymentStatus.INITIATED, held.status(), "Wallet hold accepted");
		schedule(held.paymentId(), clock.instant());
	}

	public List<String> due() {
		return db.queryForList("select payment_reference from payment_execution where due_at <= ? "
				+ "order by due_at, payment_id limit 100", String.class, Timestamp.from(clock.instant()));
	}

	public void deferFailedClaim(String reference) {
		var now = clock.instant();
		// Leave another worker's submission deadline, scheduled query or completed job untouched.
		db.update("update payment_execution set due_at=? where payment_reference=? and due_at<=? "
				+ "and (status='FUNDS_HELD' or decision is not null)",
				Timestamp.from(now.plusSeconds(5)), reference, Timestamp.from(now));
	}

	public Job lock(String ref) {
		return db.queryForObject("select * from payment_execution where payment_reference=? for update",
				(rs, i) -> {
					var funds = new PaymentFundingCommand(rs.getObject("account_id", UUID.class),
							rs.getObject("payment_id", UUID.class), rs.getObject("agent_id", UUID.class),
							Money.of(rs.getBigDecimal("bill_amount")), Money.of(rs.getBigDecimal("fee_amount")));
					String decision = rs.getString("decision");
					return new Job(funds, ref, rs.getObject("service_id", UUID.class), rs.getString("biller_code"),
							PaymentStatus.valueOf(rs.getString("status")), instant(rs.getTimestamp("due_at")),
							instant(rs.getTimestamp("unknown_at")), rs.getInt("query_count"),
							decision == null ? null : ProviderOutcomeType.valueOf(decision), rs.getString("decision_reason"));
				}, ref);
	}

	private static Instant instant(Timestamp value) {
		return value == null ? null : value.toInstant();
	}

	public PaymentSubmission takeSubmission(Job job) {
		Map<String, String> inputs = new HashMap<>();
		db.query("select input_name,input_value from payment_submission_input where payment_id=?",
				rs -> { inputs.put(rs.getString(1), rs.getString(2)); }, job.id());
		db.update("delete from payment_submission_input where payment_id=?", job.id());
		return new PaymentSubmission(job.id(), job.reference(), job.serviceId(), Map.copyOf(inputs),
				job.funds().billAmount());
	}

	@Transactional(propagation = Propagation.MANDATORY)
	public void transition(UUID id, PaymentStatus from, PaymentStatus to, String reason) {
		PaymentStateMachine.requireAllowed(from, to);
		if (db.update("update payment_execution set status=? where payment_id=? and status=?",
				to.name(), id, from.name()) != 1) {
			throw new IllegalStateException("Stale payment transition");
		}
		Instant changedAt = clock.instant();
		db.update("insert into payment_execution_history(payment_id,status,reason,changed_at) values (?,?,?,?)",
				id, to.name(), reason, Timestamp.from(changedAt));
		audit.record(new AuditRecordCommand(null, id, "PAYMENT_STATUS_CHANGED",
				"Payment status changed from " + from + " to " + to,
				changedAt, "payment-transition:" + id + ":" + to));
	}

	public void schedule(UUID id, Instant due) {
		db.update("update payment_execution set due_at=? where payment_id=?",
				due == null ? null : Timestamp.from(due), id);
	}

	public void finishSettlement(UUID id) {
		db.update("update payment_execution set due_at=null, notification_due_at=? where payment_id=?",
				Timestamp.from(clock.instant().plus(PaymentNotificationRecovery.RETRY_DELAY)), id);
	}

	public void scheduleQuery(UUID id, Instant origin, int count, Instant due) {
		db.update("update payment_execution set unknown_at=?,query_count=? where payment_id=?",
				Timestamp.from(origin), count, id);
		schedule(id, due);
	}

	public boolean evidence(Job job, String eventId, String source, ProviderOutcomeType outcome,
			String providerRef, String reason, Instant received) {
		if (!db.queryForList("select event_id from payment_execution_evidence where event_id=?", eventId).isEmpty()) {
			return false;
		}
		db.update("insert into payment_execution_evidence values (?,?,?,?,?,?,?)", eventId, job.id(),
				source, outcome.name(), providerRef, reason, Timestamp.from(received));
		return true;
	}

	public void decide(Job job, ProviderOutcomeType outcome, String reason, Instant retryAt) {
		db.update("update payment_execution set decision=?,decision_reason=?,due_at=? where payment_id=?",
				outcome.name(), reason, Timestamp.from(retryAt), job.id());
	}

	@Override
	public Optional<Payment> findById(UUID id) {
		return history("payment_id", id);
	}

	@Override
	public Optional<Payment> findByReference(String ref) {
		return history("payment_reference", ref);
	}

	private Optional<Payment> history(String column, Object key) {
		// Rejections never enter the submission queue. Their immutable result is the sole transition.
		return db.query("select e.payment_id,e.payment_reference,h.status,h.reason,h.changed_at,h.sequence_id "
				+ "from payment_execution e join payment_execution_history h on e.payment_id=h.payment_id "
				+ "where e." + column + "=? union all "
				+ "select payment_id,payment_reference,payment_status,rejection_reason,created_at,0 "
				+ "from payment_idempotency where payment_status='REJECTED' and " + column + "=? "
				+ "order by sequence_id", rs -> {
					if (!rs.next()) {
						return Optional.empty();
					}
					var payment = new Payment(rs.getObject(1, UUID.class), rs.getString(2), clock);
					do {
						payment.transitionAt(PaymentStatus.valueOf(rs.getString(3)), rs.getString(4),
								rs.getTimestamp(5).toInstant());
					} while (rs.next());
					return Optional.of(payment);
				}, key, key);
	}
}
