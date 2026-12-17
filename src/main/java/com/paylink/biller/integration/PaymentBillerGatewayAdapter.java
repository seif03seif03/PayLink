package com.paylink.biller.integration;

import java.util.Objects;

import com.paylink.contracts.biller.BillerGatewayPort;
import com.paylink.contracts.biller.InquiryRequest;
import com.paylink.contracts.biller.InquiryResult;
import com.paylink.contracts.biller.PaymentSubmission;
import com.paylink.contracts.biller.ProviderOutcome;
import com.paylink.contracts.biller.ProviderOutcomeType;
import com.paylink.contracts.common.Money;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Component;

/** Bridges the payment contract to the provider-specific biller gateways. */
@Component
public class PaymentBillerGatewayAdapter implements BillerGatewayPort {
	private final BillerGatewayFactory gateways;
	private final JdbcTemplate jdbc;

	public PaymentBillerGatewayAdapter(BillerGatewayFactory gateways, JdbcTemplate jdbc) {
		this.gateways = gateways;
		this.jdbc = jdbc;
	}

	@Override
	public InquiryResult inquire(InquiryRequest request) {
		var result = gateways.forBiller(request.billerCode()).inquire(
				new com.paylink.biller.integration.InquiryRequest(request.billerCode(),
						request.serviceCode(), request.customerInputs()));
		if (result.billerReference() == null || result.billerReference().isBlank()) {
			throw new IllegalStateException("Biller inquiry returned no reference");
		}
		return new InquiryResult(Money.of(result.billAmount()), result.billerReference());
	}

	@Override
	public ProviderOutcome submit(PaymentSubmission submission) {
		var details = jdbc.queryForObject("select e.biller_code, q.provider_inquiry_reference "
				+ "from payment_execution e join quote_snapshot q on q.consumed_by_payment_id=e.payment_id "
				+ "where e.payment_id=? and e.payment_reference=?",
				(rs, row) -> new SubmissionDetails(rs.getString(1), rs.getString(2)),
				submission.paymentId(), submission.paymentReference());
		Objects.requireNonNull(details);
		if (details.reference() == null || details.reference().isBlank()) {
			throw new IllegalStateException("Quote has no biller inquiry reference");
		}
		return convert(gateways.forBiller(details.biller()).submit(
				new com.paylink.biller.integration.PaymentSubmission(details.biller(),
						submission.paymentReference(), details.reference(), submission.billAmount().amount(),
						submission.customerInputs())));
	}

	@Override
	public ProviderOutcome queryStatus(String paymentReference) {
		String biller = jdbc.queryForObject("select biller_code from payment_execution where payment_reference=?",
				String.class, paymentReference);
		return convert(gateways.forBiller(biller).queryStatus(paymentReference));
	}

	private ProviderOutcome convert(com.paylink.biller.integration.ProviderOutcome outcome) {
		ProviderOutcomeType type = switch (outcome.type()) {
			case COMPLETED -> ProviderOutcomeType.COMPLETED;
			case FAILED -> ProviderOutcomeType.FAILED;
			case UNKNOWN -> ProviderOutcomeType.UNKNOWN;
			case ACCEPTED -> ProviderOutcomeType.PENDING;
		};
		return new ProviderOutcome(type, outcome.billerReference(), outcome.message());
	}

	private record SubmissionDetails(String biller, String reference) {
	}
}
