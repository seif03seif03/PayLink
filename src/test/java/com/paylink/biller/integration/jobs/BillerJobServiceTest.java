package com.paylink.biller.integration.jobs;

import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;

import com.paylink.biller.integration.BillerGatewayFactory;
import com.paylink.biller.integration.resolution.PaymentResolutionPort;
import tools.jackson.databind.ObjectMapper;
import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.util.UUID;

import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.ObjectProvider;

class BillerJobServiceTest {

	private final BillerJobRepository repository = mock(BillerJobRepository.class);
	private final BillerGatewayFactory gatewayFactory = mock(BillerGatewayFactory.class);
	@SuppressWarnings("unchecked")
	private final ObjectProvider<PaymentResolutionPort> resolutionProvider =
			(ObjectProvider<PaymentResolutionPort>) mock(ObjectProvider.class);
	private final BillerJobService service = new BillerJobService(
			repository,
			gatewayFactory,
			resolutionProvider,
			new ObjectMapper(),
			Clock.systemUTC());

	@Test
	void schedulesAllConfiguredRequeriesRelativeToInitialSubmitTime() {
		Instant submittedAt = Instant.parse("2026-12-11T12:00:00Z");

		service.scheduleRequeries("electroco", "pay-1", submittedAt);

		verify(repository).enqueue(
				any(UUID.class),
				eq(BillerJobType.REQUERY),
				eq("ELECTROCO"),
				eq("pay-1"),
				eq(1),
				eq(submittedAt.plus(Duration.ofMinutes(1))),
				eq(""));
		verify(repository).enqueue(
				any(UUID.class),
				eq(BillerJobType.REQUERY),
				eq("ELECTROCO"),
				eq("pay-1"),
				eq(2),
				eq(submittedAt.plus(Duration.ofMinutes(5))),
				eq(""));
		verify(repository).enqueue(
				any(UUID.class),
				eq(BillerJobType.REQUERY),
				eq("ELECTROCO"),
				eq("pay-1"),
				eq(3),
				eq(submittedAt.plus(Duration.ofMinutes(15))),
				eq(""));
	}
}
