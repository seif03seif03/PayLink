package com.paylink.biller.integration.jobs;

import com.paylink.biller.integration.BillerGateway;
import com.paylink.biller.integration.BillerGatewayFactory;
import com.paylink.biller.integration.BillerGatewayNotFoundException;
import com.paylink.biller.integration.PaymentSubmission;
import com.paylink.biller.integration.ProviderOutcome;
import com.paylink.biller.integration.ProviderOutcomeType;
import com.paylink.biller.integration.BillerCommunicationException;
import com.paylink.biller.integration.callback.PaymentResolutionUnavailableException;
import com.paylink.biller.integration.resolution.PaymentEvidence;
import com.paylink.biller.integration.resolution.PaymentResolution;
import com.paylink.biller.integration.resolution.PaymentResolutionPort;
import com.paylink.biller.integration.resolution.ResolutionSource;
import tools.jackson.core.JacksonException;
import tools.jackson.databind.ObjectMapper;
import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.util.List;
import java.util.Locale;
import java.util.Optional;
import java.util.Objects;
import java.util.UUID;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.ObjectProvider;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
public class BillerJobService {

	private static final Logger LOGGER = LoggerFactory.getLogger(BillerJobService.class);
	private static final List<Duration> REQUERY_OFFSETS = List.of(
			Duration.ofMinutes(1),
			Duration.ofMinutes(5),
			Duration.ofMinutes(15));

	private final BillerJobRepository jobRepository;
	private final BillerGatewayFactory gatewayFactory;
	private final ObjectProvider<PaymentResolutionPort> paymentResolutionProvider;
	private final ObjectMapper objectMapper;
	private final Clock clock;

	public BillerJobService(
			BillerJobRepository jobRepository,
			BillerGatewayFactory gatewayFactory,
			ObjectProvider<PaymentResolutionPort> paymentResolutionProvider,
			ObjectMapper objectMapper,
			Clock clock) {
		this.jobRepository = jobRepository;
		this.gatewayFactory = gatewayFactory;
		this.paymentResolutionProvider = paymentResolutionProvider;
		this.objectMapper = objectMapper;
		this.clock = clock;
	}

	@Transactional
	public void enqueueSubmission(PaymentSubmission submission, Instant submittedAt) {
		Objects.requireNonNull(submission, "submission must not be null");
		Objects.requireNonNull(submittedAt, "submittedAt must not be null");
		String payload = serialize(submission);
		jobRepository.enqueue(
				UUID.randomUUID(),
				BillerJobType.SUBMIT,
				submission.billerCode().toUpperCase(Locale.ROOT),
				submission.paymentReference(),
				0,
				submittedAt,
				payload);
	}

	@Transactional
	public void scheduleRequeries(String billerCode, String paymentReference, Instant initialSubmitTime) {
		if (billerCode == null || billerCode.isBlank()
				|| paymentReference == null || paymentReference.isBlank()) {
			throw new IllegalArgumentException("billerCode and paymentReference must not be blank");
		}
		Objects.requireNonNull(initialSubmitTime, "initialSubmitTime must not be null");
		for (int index = 0; index < REQUERY_OFFSETS.size(); index++) {
			jobRepository.enqueue(
					UUID.randomUUID(),
					BillerJobType.REQUERY,
					billerCode.toUpperCase(Locale.ROOT),
					paymentReference,
					index + 1,
					initialSubmitTime.plus(REQUERY_OFFSETS.get(index)),
					"");
		}
	}

	@Transactional
	public int processDueJobs(int limit) {
		PaymentResolutionPort paymentResolution = paymentResolutionProvider.getIfAvailable();
		if (paymentResolution == null) {
			throw new PaymentResolutionUnavailableException();
		}
		List<BillerJobRecord> jobs = jobRepository.claimDue(clock.instant(), limit);
		for (BillerJobRecord job : jobs) {
			process(job, paymentResolution);
		}
		return jobs.size();
	}

	private void process(BillerJobRecord job, PaymentResolutionPort paymentResolution) {
		try {
			Optional<PaymentEvidence> payment = paymentResolution.findByReference(job.paymentReference());
			if (payment.isEmpty()) {
				throw new IllegalStateException("Payment reference is not known to Payment Processing");
			}
			if (isTerminal(payment.get().status())) {
				jobRepository.markCompleted(job.jobId());
				return;
			}
			BillerGateway gateway = gatewayFactory.forBiller(job.billerCode());
			ProviderOutcome outcome = job.jobType() == BillerJobType.SUBMIT
					? gateway.submit(deserialize(job.payload()))
					: gateway.queryStatus(job.paymentReference());
			handleOutcome(job, outcome, payment.get(), paymentResolution);
			jobRepository.markCompleted(job.jobId());
		} catch (BillerGatewayNotFoundException
				| BillerCommunicationException
				| JacksonException
				| IllegalArgumentException
				| IllegalStateException exception) {
			jobRepository.markFailed(job.jobId(), exception.getClass().getSimpleName());
			LOGGER.error("Biller job {} failed: {}", job.jobId(), exception.getMessage(), exception);
		}
	}

	private void handleOutcome(
			BillerJobRecord job,
			ProviderOutcome outcome,
			PaymentEvidence evidence,
			PaymentResolutionPort paymentResolution) {
		if (outcome.type() == ProviderOutcomeType.COMPLETED
				|| outcome.type() == ProviderOutcomeType.FAILED) {
			paymentResolution.resolve(new PaymentResolution(
					"BILLER-RESOLUTION-" + job.paymentReference(),
					job.paymentReference(),
					outcome.type(),
					evidence.billAmount(),
					job.jobType() == BillerJobType.SUBMIT
							? ResolutionSource.BILLER_SUBMISSION
							: ResolutionSource.STATUS_QUERY,
					outcome.message()));
		} else if (job.jobType() == BillerJobType.SUBMIT) {
			scheduleRequeries(job.billerCode(), job.paymentReference(), clock.instant());
		}
	}

	private PaymentSubmission deserialize(String payload) {
		return objectMapper.readValue(payload, PaymentSubmission.class);
	}

	private String serialize(PaymentSubmission submission) {
		try {
			return objectMapper.writeValueAsString(submission);
		} catch (JacksonException exception) {
			throw new IllegalArgumentException("Unable to persist biller submission", exception);
		}
	}

	private boolean isTerminal(String status) {
		if (status == null) {
			return false;
		}
		String normalized = status.trim().toUpperCase(Locale.ROOT);
		return "COMPLETED".equals(normalized)
				|| "FAILED".equals(normalized)
				|| "REJECTED".equals(normalized)
				|| "REFUNDED".equals(normalized);
	}
}
