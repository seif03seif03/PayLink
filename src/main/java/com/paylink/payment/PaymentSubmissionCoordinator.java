package com.paylink.payment;

import java.time.Clock;
import java.util.function.Consumer;

import com.paylink.biller.integration.BillerGatewayFactory;
import com.paylink.biller.integration.PaymentSubmission;
import com.paylink.biller.integration.ProviderOutcome;
import com.paylink.biller.integration.ProviderOutcomeType;
import com.paylink.biller.integration.jobs.BillerJobService;
import com.paylink.biller.integration.resolution.PaymentResolution;
import com.paylink.biller.integration.resolution.ResolutionSource;
import org.springframework.stereotype.Component;
import org.springframework.transaction.PlatformTransactionManager;
import org.springframework.transaction.TransactionDefinition;
import org.springframework.transaction.support.TransactionTemplate;

@Component
public class PaymentSubmissionCoordinator {

	private final BillerJobService jobService;
	private final BillerGatewayFactory gatewayFactory;
	private final Clock clock;
	private final TransactionTemplate transactions;

	public PaymentSubmissionCoordinator(
			BillerJobService jobService,
			BillerGatewayFactory gatewayFactory,
			PlatformTransactionManager transactionManager,
			Clock clock) {
		this.jobService = jobService;
		this.gatewayFactory = gatewayFactory;
		this.clock = clock;
		this.transactions = new TransactionTemplate(transactionManager);
		this.transactions.setIsolationLevel(TransactionDefinition.ISOLATION_READ_COMMITTED);
	}

	public ProviderOutcome submit(
			PaymentSubmission submission,
			Runnable markSentToBiller,
			Consumer<PaymentResolution> resolutionHandler) {
		transactions.executeWithoutResult(status -> {
			markSentToBiller.run();
			jobService.scheduleRequeries(
					submission.billerCode(), submission.paymentReference(), clock.instant());
		});

		ProviderOutcome outcome;
		try {
			outcome = gatewayFactory.forBiller(submission.billerCode()).submit(submission);
		} catch (RuntimeException exception) {
			outcome = new ProviderOutcome(
					ProviderOutcomeType.UNKNOWN,
					submission.paymentReference(),
					submission.billerReference(),
					null,
					"Biller response is uncertain");
		}

		resolutionHandler.accept(new PaymentResolution(
				"SUBMIT-" + submission.paymentReference(),
				submission.paymentReference(),
				outcome.type(),
				submission.billAmount(),
				ResolutionSource.BILLER_SUBMISSION,
				outcome.message()));
		return outcome;
	}
}
