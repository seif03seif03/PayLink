package com.paylink.biller.integration;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import java.math.BigDecimal;
import java.time.Clock;
import java.util.Map;
import java.util.Optional;
import java.util.UUID;

import com.paylink.biller.integration.resolution.PaymentResolution;
import com.paylink.biller.integration.resolution.PaymentResolutionRouter;
import com.paylink.biller.integration.resolution.ResolutionSource;
import com.paylink.contracts.common.Money;
import com.paylink.payment.PaymentProcessingService;
import com.paylink.payment.application.PaymentExecutionService;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.jdbc.datasource.DriverManagerDataSource;

class PaymentBillerBridgeTests {
	private final UUID id = UUID.randomUUID();
	private final String reference = "PAY-" + id;
	private JdbcTemplate jdbc;
	private BillerGatewayFactory factory;
	private BillerGateway provider;

	@BeforeEach
	void setUp() {
		var dataSource = new DriverManagerDataSource("jdbc:h2:mem:" + UUID.randomUUID() + ";DB_CLOSE_DELAY=-1", "sa", "");
		jdbc = new JdbcTemplate(dataSource);
		jdbc.execute("create table payment_execution(payment_id uuid, payment_reference varchar(100), "
				+ "biller_code varchar(100), status varchar(30), bill_amount decimal(12,2))");
		jdbc.execute("create table quote_snapshot(consumed_by_payment_id uuid, provider_inquiry_reference varchar(255))");
		jdbc.update("insert into payment_execution values (?,?,?,?,?)", id, reference, "ELECTROCO", "UNKNOWN", 10);
		jdbc.update("insert into quote_snapshot values (?,?)", id, "provider-ref");
		factory = mock(BillerGatewayFactory.class);
		provider = mock(BillerGateway.class);
		when(factory.forBiller("ELECTROCO")).thenReturn(provider);
	}

	@Test
	void submitsStoredReferenceAndOnlyTheBillAmount() {
		when(provider.submit(any())).thenReturn(new ProviderOutcome(ProviderOutcomeType.COMPLETED,
				reference, "receipt", "event", "paid"));
		var bridge = new PaymentBillerGatewayAdapter(factory, jdbc);
		var outcome = bridge.submit(new com.paylink.contracts.biller.PaymentSubmission(id, reference,
				UUID.randomUUID(), Map.of("meter", "123"), Money.of(new BigDecimal("10.00"))));
		verify(provider).submit(new PaymentSubmission("ELECTROCO", reference, "provider-ref",
				new BigDecimal("10.00"), Map.of("meter", "123")));
		assertEquals(com.paylink.contracts.biller.ProviderOutcomeType.COMPLETED, outcome.type());
	}

	@Test
	void callbackRoutesToAccountPaymentsOnlyAfterAmountValidation() {
		var legacy = mock(PaymentProcessingService.class);
		var current = mock(PaymentExecutionService.class);
		when(legacy.findByReference(reference)).thenReturn(Optional.empty());
		var router = new PaymentResolutionRouter(legacy, current, jdbc, Clock.systemUTC());
		var wrong = new PaymentResolution("event-1", reference, ProviderOutcomeType.COMPLETED,
				new BigDecimal("11.00"), ResolutionSource.CALLBACK, "paid");
		assertThrows(IllegalArgumentException.class, () -> router.resolve(wrong));
		verify(current, never()).resolve(any());
		var valid = new PaymentResolution("event-1", reference, ProviderOutcomeType.COMPLETED,
				new BigDecimal("10.00"), ResolutionSource.CALLBACK, "paid");
		router.resolve(valid);
		verify(current).resolve(any());
		verify(legacy, never()).resolve(any());
	}
}
