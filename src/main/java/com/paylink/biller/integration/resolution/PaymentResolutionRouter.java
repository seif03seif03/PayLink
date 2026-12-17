package com.paylink.biller.integration.resolution;

import java.sql.Timestamp;
import java.time.Clock;
import java.time.LocalDate;
import java.time.ZoneId;
import java.util.ArrayList;
import java.util.List;
import java.util.Optional;

import com.paylink.payment.PaymentProcessingService;
import com.paylink.payment.application.PaymentExecutionService;
import org.springframework.context.annotation.Primary;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Component;

/** Routes provider evidence to the payment implementation that owns the reference. */
@Component
@Primary
public class PaymentResolutionRouter implements PaymentResolutionPort {
	private static final ZoneId ZONE = ZoneId.of("Africa/Cairo");
	private final PaymentProcessingService ownerPayments;
	private final PaymentExecutionService accountPayments;
	private final JdbcTemplate jdbc;
	private final Clock clock;

	public PaymentResolutionRouter(PaymentProcessingService ownerPayments, PaymentExecutionService accountPayments,
			JdbcTemplate jdbc, Clock clock) {
		this.ownerPayments = ownerPayments;
		this.accountPayments = accountPayments;
		this.jdbc = jdbc;
		this.clock = clock;
	}

	@Override
	public Optional<PaymentEvidence> findByReference(String reference) {
		var owner = ownerPayments.findByReference(reference);
		var account = accountEvidence(reference);
		if (owner.isPresent() && account.isPresent()) {
			throw new IllegalStateException("Payment reference exists in both payment systems");
		}
		return owner.isPresent() ? owner : account;
	}

	private Optional<PaymentEvidence> accountEvidence(String reference) {
		return jdbc.query("select payment_reference,biller_code,status,bill_amount from payment_execution "
				+ "where payment_reference=?", (rs, row) -> new PaymentEvidence(rs.getString(1),
						rs.getString(2), rs.getString(3), rs.getBigDecimal(4)), reference).stream().findFirst();
	}

	@Override
	public List<PaymentEvidence> findUnknownByBillerAndDate(String billerCode, LocalDate date) {
		var result = new ArrayList<>(ownerPayments.findUnknownByBillerAndDate(billerCode, date));
		result.addAll(jdbc.query("select e.payment_reference,e.biller_code,e.status,e.bill_amount "
				+ "from payment_execution e join payment_execution_history h on h.payment_id=e.payment_id "
				+ "where e.biller_code=? and e.status='UNKNOWN' and h.status='FUNDS_HELD' "
				+ "and h.changed_at>=? and h.changed_at<?", (rs, row) -> new PaymentEvidence(
						rs.getString(1), rs.getString(2), rs.getString(3), rs.getBigDecimal(4)),
				billerCode, Timestamp.from(date.atStartOfDay(ZONE).toInstant()),
				Timestamp.from(date.plusDays(1).atStartOfDay(ZONE).toInstant())));
		if (result.stream().map(PaymentEvidence::paymentReference).distinct().count() != result.size()) {
			throw new IllegalStateException("Payment reference exists in both payment systems");
		}
		return List.copyOf(result);
	}

	@Override
	public void resolve(PaymentResolution resolution) {
		PaymentEvidence evidence = findByReference(resolution.paymentReference())
				.orElseThrow(() -> new IllegalArgumentException("Payment reference not found"));
		if (resolution.billAmount() == null || evidence.billAmount().compareTo(resolution.billAmount()) != 0) {
			throw new IllegalArgumentException("Resolution amount does not match the stored payment amount");
		}
		if (accountEvidence(resolution.paymentReference()).isEmpty()) {
			ownerPayments.resolve(resolution);
			return;
		}
		var outcome = switch (resolution.outcome()) {
			case COMPLETED -> com.paylink.contracts.biller.ProviderOutcomeType.COMPLETED;
			case FAILED -> com.paylink.contracts.biller.ProviderOutcomeType.FAILED;
			case UNKNOWN -> com.paylink.contracts.biller.ProviderOutcomeType.UNKNOWN;
			case ACCEPTED -> com.paylink.contracts.biller.ProviderOutcomeType.PENDING;
		};
		var source = switch (resolution.source()) {
			case CALLBACK -> com.paylink.contracts.payment.ResolutionSource.CALLBACK;
			case RECONCILIATION -> com.paylink.contracts.payment.ResolutionSource.RECONCILIATION;
			case STATUS_QUERY, BILLER_SUBMISSION -> com.paylink.contracts.payment.ResolutionSource.STATUS_QUERY;
		};
		accountPayments.resolve(new com.paylink.contracts.payment.PaymentResolution(resolution.paymentReference(),
				resolution.eventId(), source, outcome, null, resolution.message(), clock.instant()));
	}
}
