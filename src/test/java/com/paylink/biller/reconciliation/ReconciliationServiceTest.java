package com.paylink.biller.reconciliation;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import com.paylink.biller.integration.ProviderOutcomeType;
import com.paylink.biller.integration.resolution.PaymentEvidence;
import com.paylink.biller.integration.resolution.PaymentResolution;
import com.paylink.biller.integration.resolution.PaymentResolutionPort;
import com.paylink.biller.integration.resolution.ResolutionSource;
import java.math.BigDecimal;
import java.time.Clock;
import java.time.Instant;
import java.time.LocalDate;
import java.time.ZoneOffset;
import java.util.List;
import java.util.Optional;
import java.util.UUID;

import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.ObjectProvider;

class ReconciliationServiceTest {

	private final ReconciliationRepository repository = mock(ReconciliationRepository.class);
	@SuppressWarnings("unchecked")
	private final ObjectProvider<PaymentResolutionPort> portProvider =
			(ObjectProvider<PaymentResolutionPort>) mock(ObjectProvider.class);
	private final PaymentResolutionPort paymentPort = mock(PaymentResolutionPort.class);
	private final ReconciliationService service = new ReconciliationService(
			new SettlementFileParser(),
			repository,
			portProvider,
			Clock.fixed(Instant.parse("2026-12-11T00:00:00Z"), ZoneOffset.UTC));

	@Test
	void retrievesPersistedReportAndRejectsUnknownBatchIds() {
		UUID batchId = UUID.randomUUID();
		ReconciliationReport report = new ReconciliationReport(
			batchId,
			"ELECTROCO",
			LocalDate.of(2026, 12, 10),
			List.of());
		when(repository.findReport(batchId)).thenReturn(Optional.of(report));

		assertEquals(report, service.getReport(batchId));
		assertThrows(
			ReconciliationNotFoundException.class,
			() -> service.getReport(UUID.randomUUID()));
	}

	@Test
	void onlyExplicitNoPaymentEvidenceFailsAnUnknownPayment() {
		LocalDate businessDate = LocalDate.of(2026, 12, 10);
		PaymentEvidence evidence = new PaymentEvidence(
				"pay-1",
				"ELECTROCO",
				"UNKNOWN",
				new BigDecimal("25.00"));
		when(portProvider.getIfAvailable()).thenReturn(paymentPort);
		when(repository.createBatch(
				any(UUID.class),
				eq("ELECTROCO"),
				eq(businessDate),
				eq("settlement.csv"),
				anyString(),
				any(Instant.class)))
				.thenReturn(true);
		when(paymentPort.findByReference("pay-1")).thenReturn(Optional.of(evidence));
		when(paymentPort.findUnknownByBillerAndDate("ELECTROCO", businessDate)).thenReturn(List.of());

		ReconciliationReport report = service.reconcile(
				"electroco",
				businessDate,
				"settlement.csv",
				"payment_reference,biller_reference,amount,status\npay-1,bill-1,25.00,NOT_RECEIVED");

		assertEquals("RESOLVED_FAILED", report.lines().get(0).result());
		verify(paymentPort).resolve(any(PaymentResolution.class));
		org.mockito.ArgumentCaptor<PaymentResolution> resolution =
				org.mockito.ArgumentCaptor.forClass(PaymentResolution.class);
		verify(paymentPort).resolve(resolution.capture());
		assertEquals(ProviderOutcomeType.FAILED, resolution.getValue().outcome());
		assertEquals(ResolutionSource.RECONCILIATION, resolution.getValue().source());
	}

	@Test
	void unknownPaymentMissingFromFileStaysUnknownAndIsFlaggedForSupport() {
		LocalDate businessDate = LocalDate.of(2026, 12, 10);
		PaymentEvidence unknown = new PaymentEvidence(
				"pay-unknown",
				"ELECTROCO",
				"UNKNOWN",
				new BigDecimal("15.00"));
		when(portProvider.getIfAvailable()).thenReturn(paymentPort);
		when(repository.createBatch(
				any(UUID.class),
				eq("ELECTROCO"),
				eq(businessDate),
				eq("settlement.csv"),
				anyString(),
				any(Instant.class)))
				.thenReturn(true);
		when(paymentPort.findByReference("pay-file")).thenReturn(Optional.empty());
		when(paymentPort.findUnknownByBillerAndDate("ELECTROCO", businessDate))
				.thenReturn(List.of(unknown));

		ReconciliationReport report = service.reconcile(
				"ELECTROCO",
				businessDate,
				"settlement.csv",
				"payment_reference,biller_reference,amount,status\npay-file,bill-2,10.00,SETTLED");

		assertEquals(2, report.lines().size());
		assertEquals(2, report.supportReviewCount());
		assertEquals("SUPPORT_REVIEW", report.lines().get(1).result());
		assertEquals("Unknown payment is absent from the settlement file",
				report.lines().get(1).differenceReason());
		verify(paymentPort, never()).resolve(any(PaymentResolution.class));
	}
}
