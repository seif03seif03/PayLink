package com.paylink.payment;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.inOrder;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

import java.math.BigDecimal;
import java.time.Clock;
import java.time.Instant;
import java.time.ZoneOffset;
import java.util.List;
import java.util.Map;

import com.paylink.biller.integration.BillerGateway;
import com.paylink.biller.integration.BillerGatewayFactory;
import com.paylink.biller.integration.PaymentSubmission;
import com.paylink.biller.integration.ProviderOutcome;
import com.paylink.biller.integration.ProviderOutcomeType;
import com.paylink.biller.integration.jobs.BillerJobService;
import com.paylink.biller.integration.resolution.PaymentResolution;
import org.junit.jupiter.api.Test;
import org.mockito.InOrder;
import org.springframework.transaction.PlatformTransactionManager;
import org.springframework.transaction.TransactionDefinition;
import org.springframework.transaction.support.SimpleTransactionStatus;

class PaymentSubmissionCoordinatorTest {

	@Test
	void persistsRecoveryQueriesBeforeCallingTheBiller() {
		Instant now = Instant.parse("2026-12-16T12:00:00Z");
		Clock clock = Clock.fixed(now, ZoneOffset.UTC);
		BillerJobService jobService = mock(BillerJobService.class);
		BillerGatewayFactory gatewayFactory = mock(BillerGatewayFactory.class);
		BillerGateway gateway = mock(BillerGateway.class);
		Runnable markSent = mock(Runnable.class);
		PlatformTransactionManager transactionManager = mock(PlatformTransactionManager.class);
		when(transactionManager.getTransaction(any(TransactionDefinition.class)))
				.thenReturn(new SimpleTransactionStatus());
		String paymentReference = "PL-123";
		PaymentSubmission submission = new PaymentSubmission(
				"ELECTROCO", paymentReference, "BILL-456", new BigDecimal("50.00"), Map.of());
		ProviderOutcome outcome = new ProviderOutcome(
				ProviderOutcomeType.UNKNOWN, paymentReference, "BILL-456", null, "Timeout");
		when(gatewayFactory.forBiller("ELECTROCO")).thenReturn(gateway);
		when(gateway.submit(submission)).thenReturn(outcome);
		List<PaymentResolution> resolutions = new java.util.ArrayList<>();
		PaymentSubmissionCoordinator coordinator = new PaymentSubmissionCoordinator(
				jobService, gatewayFactory, transactionManager, clock);

		coordinator.submit(submission, markSent, resolutions::add);

		InOrder order = inOrder(markSent, jobService, gatewayFactory, gateway);
		order.verify(markSent).run();
		order.verify(jobService).scheduleRequeries("ELECTROCO", paymentReference, now);
		order.verify(gatewayFactory).forBiller("ELECTROCO");
		order.verify(gateway).submit(submission);
		assertEquals(1, resolutions.size());
		assertEquals(ProviderOutcomeType.UNKNOWN, resolutions.getFirst().outcome());
	}
}
