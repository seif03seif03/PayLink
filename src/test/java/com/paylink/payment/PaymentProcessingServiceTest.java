package com.paylink.payment;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.when;
import static org.mockito.Mockito.times;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;

import java.math.BigDecimal;
import java.sql.ResultSet;
import java.sql.Timestamp;
import java.time.Clock;
import java.util.List;
import java.util.UUID;

import com.paylink.biller.integration.ProviderOutcomeType;
import com.paylink.biller.integration.resolution.PaymentResolution;
import com.paylink.biller.integration.resolution.ResolutionSource;
import com.paylink.biller.integration.BillerGatewayFactory;
import com.paylink.catalog.api.BillerCatalogPort;
import com.paylink.contracts.wallet.CaptureFundsCommand;
import com.paylink.contracts.wallet.AgentCashTransferPort;
import com.paylink.contracts.wallet.WalletPort;
import com.paylink.contracts.wallet.WalletTopUpPort;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.jdbc.core.RowMapper;
import org.springframework.transaction.PlatformTransactionManager;
import org.springframework.transaction.TransactionDefinition;
import org.springframework.transaction.support.SimpleTransactionStatus;
import tools.jackson.databind.ObjectMapper;

class PaymentProcessingServiceTest {

	private JdbcTemplate jdbc;
	private WalletPort walletPort;
	private WalletTopUpPort walletTopUpPort;
	private PaymentProcessingService service;

	@BeforeEach
	void setUp() {
		jdbc = mock(JdbcTemplate.class);
		walletPort = mock(WalletPort.class);
		walletTopUpPort = mock(WalletTopUpPort.class);
		PlatformTransactionManager transactionManager = mock(PlatformTransactionManager.class);
		when(transactionManager.getTransaction(any(TransactionDefinition.class)))
				.thenReturn(new SimpleTransactionStatus());
		service = new PaymentProcessingService(
				jdbc,
				mock(PaymentQuoteRepository.class),
				walletPort,
				mock(AgentCashTransferPort.class),
				walletTopUpPort,
				mock(BillerCatalogPort.class),
				mock(BillerGatewayFactory.class),
				mock(PaymentSubmissionCoordinator.class),
				new ObjectMapper(),
				Clock.systemUTC(),
				transactionManager,
				java.time.Duration.ofMinutes(5),
				new BigDecimal("2.50"),
				new BigDecimal("0.015"),
				new BigDecimal("1.00"));
	}

	@Test
	void cardTopUpDelegatesToWalletWithAnIdempotencyKey() {
		UUID accountId = UUID.randomUUID();
		service.topUpByCard(accountId.toString(), "SIMULATED_APPROVED",
				new BigDecimal("100.00"), "TOPUP-1");

		verify(walletTopUpPort).topUp(accountId,
				com.paylink.contracts.common.Money.of(new BigDecimal("100.00")),
				"SIMULATED_APPROVED", "TOPUP-1");
		verifyNoInteractions(jdbc);
	}

	@Test
	void definitiveFailureReleasesTheHoldAndEndsInRefunded() throws Exception {
		String reference = "PL-FAILED-1";
		when(jdbc.update(org.mockito.ArgumentMatchers.startsWith("INSERT INTO payment_resolution_event"),
				any(), any(), any(), any())).thenReturn(1);
		when(jdbc.query(org.mockito.ArgumentMatchers.startsWith("SELECT payment_id, owner_id, status"),
				any(RowMapper.class), org.mockito.ArgumentMatchers.eq(reference)))
				.thenAnswer(invocation -> {
					RowMapper<?> rowMapper = invocation.getArgument(1);
					ResultSet resultSet = mock(ResultSet.class);
					when(resultSet.getObject(1, java.util.UUID.class)).thenReturn(java.util.UUID.randomUUID());
					when(resultSet.getString(2)).thenReturn("customer-1");
					when(resultSet.getString(3)).thenReturn("SENT_TO_BILLER");
					when(resultSet.getObject(4, UUID.class)).thenReturn(null);
					when(resultSet.getBigDecimal(5)).thenReturn(new BigDecimal("50.00"));
					when(resultSet.getBigDecimal(6)).thenReturn(new BigDecimal("2.50"));
					when(resultSet.getBigDecimal(7)).thenReturn(new BigDecimal("52.50"));
					return List.of(rowMapper.mapRow(resultSet, 0));
				});

		service.resolve(new PaymentResolution(
				"event-1", reference, ProviderOutcomeType.FAILED,
				new BigDecimal("50.00"), ResolutionSource.STATUS_QUERY, "Declined"));

		verify(jdbc).update(org.mockito.ArgumentMatchers.startsWith("UPDATE payment_record SET status = ?"),
				org.mockito.ArgumentMatchers.eq("REFUNDED"), any(Timestamp.class),
				org.mockito.ArgumentMatchers.eq(reference));
		verify(jdbc, times(2)).update(
				org.mockito.ArgumentMatchers.eq("INSERT INTO payment_status_history VALUES (?, ?, ?, ?, ?, ?)"),
				any(), any(), any(), any(), any(), any());
		verify(walletPort).release(any());
		verify(walletPort, never()).capture(any());
	}

	@Test
	void successfulResolutionCapturesBillAndFeeThroughWalletPort() throws Exception {
		String reference = "PL-COMPLETED-1";
		UUID agentAccountId = UUID.randomUUID();
		stubResolutionEvent(reference, agentAccountId);

		service.resolve(new PaymentResolution(
				"event-2", reference, ProviderOutcomeType.COMPLETED,
				new BigDecimal("50.00"), ResolutionSource.STATUS_QUERY, "Paid"));

		ArgumentCaptor<CaptureFundsCommand> capture = ArgumentCaptor.forClass(CaptureFundsCommand.class);
		verify(walletPort).capture(capture.capture());
		assertEquals(new BigDecimal("50.00"), capture.getValue().billAmount().amount());
		assertEquals(new BigDecimal("2.50"), capture.getValue().feeAmount().amount());
		assertEquals(agentAccountId, capture.getValue().agentAccountId());
		assertEquals(new BigDecimal("1.00"), capture.getValue().agentCommission().amount());
		verify(jdbc, never()).update(org.mockito.ArgumentMatchers.startsWith("INSERT INTO payment_ledger_entry"),
				any(), any(), any(), any(), any());
	}

	private void stubResolutionEvent(String reference, UUID agentAccountId) throws Exception {
		when(jdbc.update(org.mockito.ArgumentMatchers.startsWith("INSERT INTO payment_resolution_event"),
				any(), any(), any(), any())).thenReturn(1);
		when(jdbc.query(org.mockito.ArgumentMatchers.startsWith("SELECT payment_id, owner_id, status"),
				any(RowMapper.class), org.mockito.ArgumentMatchers.eq(reference)))
				.thenAnswer(invocation -> {
					RowMapper<?> rowMapper = invocation.getArgument(1);
					ResultSet resultSet = mock(ResultSet.class);
					when(resultSet.getObject(1, java.util.UUID.class)).thenReturn(java.util.UUID.randomUUID());
					when(resultSet.getString(2)).thenReturn("customer-1");
					when(resultSet.getString(3)).thenReturn("SENT_TO_BILLER");
					when(resultSet.getObject(4, UUID.class)).thenReturn(agentAccountId);
					when(resultSet.getBigDecimal(5)).thenReturn(new BigDecimal("50.00"));
					when(resultSet.getBigDecimal(6)).thenReturn(new BigDecimal("2.50"));
					when(resultSet.getBigDecimal(7)).thenReturn(new BigDecimal("52.50"));
					return List.of(rowMapper.mapRow(resultSet, 0));
				});
	}
}
