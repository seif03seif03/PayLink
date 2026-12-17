package com.paylink.payment.application;

import java.time.Clock;
import java.time.Instant;
import java.util.Objects;
import java.util.UUID;
import java.util.concurrent.ExecutionException;
import java.util.concurrent.FutureTask;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.TimeoutException;

import org.springframework.context.ApplicationEventPublisher;
import org.springframework.stereotype.Service;
import org.springframework.transaction.PlatformTransactionManager;
import org.springframework.transaction.TransactionDefinition;
import org.springframework.transaction.support.TransactionTemplate;

import com.paylink.contracts.biller.BillerGatewayPort;
import com.paylink.contracts.biller.PaymentSubmission;
import com.paylink.contracts.biller.ProviderOutcome;
import com.paylink.contracts.biller.ProviderOutcomeType;
import com.paylink.contracts.payment.PaymentOutcomeEvent;
import com.paylink.contracts.payment.PaymentResolution;
import com.paylink.contracts.payment.PaymentResolutionPort;
import com.paylink.contracts.payment.PaymentStatus;
import com.paylink.payment.domain.PaymentStateMachine;
import com.paylink.payment.infrastructure.PaymentExecutionStore;
import com.paylink.payment.infrastructure.PaymentExecutionStore.Job;

@Service
public class PaymentExecutionService implements PaymentResolutionPort {
	private static final int[] QUERY_SECONDS = {60, 300, 900};
	private static final int TIMEOUT_SECONDS = 10;
	private static final int SETTLEMENT_RETRY_SECONDS = 5;
	private final PaymentExecutionStore store;
	private final TransactionTemplate transaction;
	private final BillerGatewayPort gateway;
	private final PaymentFundingService funding;
	private final ApplicationEventPublisher events;
	private final Clock clock;

	public PaymentExecutionService(PaymentExecutionStore store, PlatformTransactionManager manager,
			BillerGatewayPort gateway, PaymentFundingService funding, ApplicationEventPublisher events, Clock clock) {
		this.store = store;
		this.transaction = new TransactionTemplate(manager);
		transaction.setPropagationBehavior(TransactionDefinition.PROPAGATION_REQUIRES_NEW);
		this.gateway = gateway;
		this.funding = funding;
		this.events = events;
		this.clock = clock;
	}

	private record Claim(PaymentSubmission submission, boolean settlement) {
	}

	public void process(String ref) {
		var claim = transaction.execute(tx -> claim(store.lock(ref)));
		if (claim == null) {
			return;
		}
		if (claim.settlement()) {
			settle(ref);
			return;
		}
		var result = call(ref, claim.submission());
		accept(ref, UUID.randomUUID().toString(), claim.submission() == null ? "STATUS_QUERY" : "SUBMISSION",
				result, clock.instant());
	}

	private Claim claim(Job job) {
		var now = clock.instant();
		if (job.due() == null || now.isBefore(job.due())) {
			return null;
		}
		if (job.decision() != null) {
			store.schedule(job.id(), now.plusSeconds(SETTLEMENT_RETRY_SECONDS));
			return new Claim(null, true);
		}
		switch (job.status()) {
			case FUNDS_HELD -> {
				store.transition(job.id(), job.status(), PaymentStatus.SENT_TO_BILLER, "Submission claimed");
				store.schedule(job.id(), now.plusSeconds(TIMEOUT_SECONDS));
				return new Claim(store.takeSubmission(job), false);
			}
			case SENT_TO_BILLER -> {
				// A crashed submitter may already have reached the biller. Never submit it again.
				unknown(job, job.due(), "Submission deadline elapsed");
				return null;
			}
			case UNKNOWN -> {
				int count = job.queries() + 1;
				Instant next = count < QUERY_SECONDS.length ? job.unknownAt().plusSeconds(QUERY_SECONDS[count]) : null;
				store.scheduleQuery(job.id(), job.unknownAt(), count, next);
				return new Claim(null, false);
			}
			default -> throw new IllegalStateException("Unexpected scheduled status " + job.status());
		}
	}

	private ProviderOutcome call(String ref, PaymentSubmission submission) {
		var task = new FutureTask<ProviderOutcome>(() -> submission == null
				? gateway.queryStatus(ref) : gateway.submit(submission));
		Thread.startVirtualThread(task);
		try {
			var result = task.get(TIMEOUT_SECONDS, TimeUnit.SECONDS);
			if (result != null && result.type() != null) {
				return result;
			}
		} catch (InterruptedException interrupted) {
			Thread.currentThread().interrupt();
		} catch (ExecutionException | TimeoutException unavailable) {
			// Transport errors give no proof of refusal.
		} finally {
			task.cancel(true);
		}
		return new ProviderOutcome(ProviderOutcomeType.UNKNOWN, null, "No definitive provider response");
	}

	@Override
	public void resolve(PaymentResolution resolution) {
		if (resolution.sourceEventId() == null || resolution.sourceEventId().isBlank()) {
			throw new IllegalArgumentException("Missing evidence ID");
		}
		accept(resolution.paymentReference(), resolution.sourceEventId(), resolution.source().name(),
				new ProviderOutcome(Objects.requireNonNull(resolution.outcome()), resolution.providerReference(),
						resolution.reason()), Objects.requireNonNull(resolution.receivedAt()));
	}

	private void accept(String ref, String eventId, String source, ProviderOutcome result, Instant received) {
		boolean ready = transaction.execute(tx -> {
			var job = store.lock(ref);
			if (job.status() == PaymentStatus.FUNDS_HELD) {
				throw new IllegalStateException("Payment has not been submitted");
			}
			if (!store.evidence(job, eventId, source, result.type(), result.providerReference(),
					result.reason(), received) || job.decision() != null || PaymentStateMachine.isTerminal(job.status())) {
				return false;
			}
			if (result.type() == ProviderOutcomeType.COMPLETED || result.type() == ProviderOutcomeType.FAILED) {
				// Settle immediately after commit. Keep a delayed retry if the wallet fails or we crash.
				store.decide(job, result.type(), result.reason(), clock.instant().plusSeconds(SETTLEMENT_RETRY_SECONDS));
				return true;
			}
			if (job.status() == PaymentStatus.SENT_TO_BILLER && result.type() == ProviderOutcomeType.UNKNOWN) {
				unknown(job, clock.instant(), result.reason());
			}
			return false;
		});
		if (ready) {
			settle(ref);
		}
	}

	private void unknown(Job job, Instant origin, String reason) {
		store.transition(job.id(), job.status(), PaymentStatus.UNKNOWN, reason);
		store.scheduleQuery(job.id(), origin, 0, origin.plusSeconds(QUERY_SECONDS[0]));
	}

	private void settle(String ref) {
		transaction.executeWithoutResult(tx -> {
			var job = store.lock(ref);
			if (PaymentStateMachine.isTerminal(job.status())) {
				return;
			}
			var funds = job.funds();
			boolean failed = job.decision() == ProviderOutcomeType.FAILED;
			var outcome = failed ? PaymentStatus.FAILED : PaymentStatus.COMPLETED;
			String reason = failed && (job.reason() == null || job.reason().isBlank())
					? "Provider refused payment" : job.reason();
			store.transition(job.id(), job.status(), outcome, reason);
			funding.applyDefinitiveOutcome(funds, job.decision(), reason);
			if (failed) {
				store.transition(job.id(), outcome, PaymentStatus.REFUNDED, "Wallet hold released");
			}
			store.finishSettlement(job.id());
			events.publishEvent(new PaymentOutcomeEvent(job.id(), job.id(), funds.accountId(), ref, outcome,
					funds.billAmount(), funds.feeAmount(), funds.totalAmount(), reason, clock.instant(), job.biller()));
		});
	}
}
