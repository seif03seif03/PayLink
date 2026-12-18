package com.paylink.payment.application;

import java.math.BigDecimal;
import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.time.Clock;
import java.util.HexFormat;
import java.util.Map;
import java.util.Objects;
import java.util.UUID;

import org.springframework.stereotype.Service;

import com.paylink.contracts.catalog.BillerCatalogPort;
import com.paylink.contracts.catalog.ServiceUnavailableException;
import com.paylink.contracts.common.Money;
import com.paylink.contracts.fraud.FraudCheckPort;
import com.paylink.contracts.fraud.FraudCheckRequest;
import com.paylink.contracts.fraud.FraudDecision;
import com.paylink.contracts.payment.PaymentStatus;
import com.paylink.contracts.payment.QuoteConsumptionCommand;
import com.paylink.contracts.payment.QuotePort;
import com.paylink.contracts.payment.QuoteSnapshot;

/** Creates a payment once, returning the stored result for exact idempotent replays. */
@Service
public class PaymentInitiationService {
	private static final Money CONFLICT_ATTEMPT_AMOUNT = Money.of(BigDecimal.ZERO);

	private final QuotePort quotePort;
	private final BillerCatalogPort catalog;
	private final FraudCheckPort fraudCheckPort;
	private final PaymentLimitService paymentLimitService;
	private final PaymentFundingService paymentFundingService;
	private final PaymentIdempotencyPort idempotencyPort;
	private final PaymentSubmissionQueue queue;
	private final Clock clock;

	public PaymentInitiationService(QuotePort quotePort, FraudCheckPort fraudCheckPort,
			PaymentLimitService paymentLimitService, PaymentFundingService paymentFundingService,
			PaymentIdempotencyPort idempotencyPort,
			PaymentSubmissionQueue queue, Clock clock, BillerCatalogPort catalog) {
		this.catalog = Objects.requireNonNull(catalog);
		this.queue = Objects.requireNonNull(queue);
		this.quotePort = Objects.requireNonNull(quotePort, "quotePort must not be null");
		this.fraudCheckPort = Objects.requireNonNull(fraudCheckPort,
				"fraudCheckPort must not be null");
		this.paymentLimitService = Objects.requireNonNull(paymentLimitService,
				"paymentLimitService must not be null");
		this.paymentFundingService = Objects.requireNonNull(paymentFundingService,
				"paymentFundingService must not be null");
		this.idempotencyPort = Objects.requireNonNull(idempotencyPort,
				"idempotencyPort must not be null");
		this.clock = Objects.requireNonNull(clock, "clock must not be null");
	}

	public PaymentInitiationResult initiate(PaymentInitiationCommand command) {
		Objects.requireNonNull(command, "command must not be null");
		String fingerprint = fingerprint(command);
		PaymentIdempotencyResolution resolution = idempotencyPort.resolve(command.accountId(),
				command.idempotencyKey(), fingerprint, () -> initiateFirstRequest(command));
		if (resolution.conflict()) {
			recordConflict(command);
			throw new IdempotencyConflictException();
		}
		return resolution.result();
	}

	private PaymentInitiationResult initiateFirstRequest(PaymentInitiationCommand command) {
		UUID paymentId = UUID.randomUUID();
		QuoteSnapshot quote = quotePort.consume(new QuoteConsumptionCommand(command.quoteId(),
				command.accountId(), command.agentAccountId(), paymentId, command.billerCode(),
				command.serviceCode(), command.customerInputFingerprint(), clock.instant()));
		var funds = new PaymentFundingCommand(quote.accountId(), paymentId, quote.agentAccountId(),
				quote.billAmount(), quote.feeAmount());
		FraudDecision fraud = Objects.requireNonNull(fraudCheckPort.checkNewAttempt(
				new FraudCheckRequest(funds.payerAccountId(), paymentId, quote.totalAmount(),
						paymentId.toString())), "fraud check returned no decision");
		if (!fraud.approved()) {
			return rejected(paymentId, fraud.reason());
		}
		if (quote.providerInquiryReference() == null || quote.providerInquiryReference().isBlank()) {
			return rejected(paymentId, "QUOTE_REQUIRES_NEW_INQUIRY");
		}
		com.paylink.contracts.catalog.BillerServiceDefinition service;
		try {
			service = catalog.findActiveService(quote.billerCode(), quote.serviceCode());
		} catch (ServiceUnavailableException unavailable) {
			return rejected(paymentId, "SERVICE_UNAVAILABLE");
		}
		if (service == null || !service.active() || !quote.serviceId().equals(service.serviceId())
				|| !quote.billerCode().equals(service.billerCode()) || !quote.serviceCode().equals(service.serviceCode())) {
			return rejected(paymentId, "SERVICE_UNAVAILABLE");
		}
		PaymentLimitDecision limit = paymentLimitService.checkAndReserve(new PaymentLimitCommand(
				funds.payerAccountId(), paymentId.toString(), quote.billAmount()));
		if (!limit.permitted()) {
			return rejected(paymentId, limit.rejectionReason());
		}
		queue.prepare(paymentId, quote);
		PaymentFundingDecision funding = paymentFundingService.hold(funds);
		if (!funding.held()) {
			queue.discard(paymentId);
			return rejected(paymentId, funding.rejectionReason());
		}
		var result = fundsHeld(paymentId);
		queue.enqueue(result, quote, command.customerInputs());
		return result;
	}

	private void recordConflict(PaymentInitiationCommand command) {
		UUID attemptId = UUID.randomUUID();
		UUID payer = Objects.requireNonNullElse(command.agentAccountId(), command.accountId());
		fraudCheckPort.checkNewAttempt(new FraudCheckRequest(payer, attemptId,
				CONFLICT_ATTEMPT_AMOUNT, attemptId.toString(), true));
	}

	private static PaymentInitiationResult fundsHeld(UUID paymentId) {
		return new PaymentInitiationResult(paymentId, "PAY-" + paymentId, PaymentStatus.FUNDS_HELD,
				null);
	}

	private static PaymentInitiationResult rejected(UUID paymentId, String reason) {
		if (reason == null || reason.isBlank()) {
			throw new IllegalStateException("rejected fraud or limit decision has no reason");
		}
		return new PaymentInitiationResult(paymentId, "PAY-" + paymentId, PaymentStatus.REJECTED,
				reason);
	}

	static String fingerprint(PaymentInitiationCommand command) {
		// Preserve existing hashes for unambiguous keys. Length-prefix fields containing a separator.
		if (command.billerCode().contains("|") || command.serviceCode().contains("|")) {
			return BillInquiryService.fingerprint(Map.of("quote", command.quoteId().toString(),
					"agent", String.valueOf(command.agentAccountId()), "biller", command.billerCode(),
					"service", command.serviceCode(), "inputs", command.customerInputFingerprint()));
		}
		String canonical = command.quoteId() + "|" + command.agentAccountId() + "|"
				+ command.billerCode() + "|" + command.serviceCode() + "|"
				+ command.customerInputFingerprint();
		try {
			return HexFormat.of().formatHex(MessageDigest.getInstance("SHA-256")
					.digest(canonical.getBytes(StandardCharsets.UTF_8)));
		} catch (NoSuchAlgorithmException exception) {
			throw new IllegalStateException("SHA-256 is unavailable", exception);
		}
	}
}
