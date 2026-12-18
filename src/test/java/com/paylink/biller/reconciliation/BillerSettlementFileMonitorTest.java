package com.paylink.biller.reconciliation;

import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import com.paylink.biller.integration.callback.PaymentResolutionUnavailableException;
import com.paylink.catalog.domain.Biller;
import com.paylink.catalog.domain.BillerRepository;
import java.nio.file.Files;
import java.nio.file.Path;
import java.time.Clock;
import java.time.Instant;
import java.time.LocalDate;
import java.time.ZoneOffset;
import java.util.List;
import java.util.UUID;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;
import org.springframework.context.ApplicationEventPublisher;

class BillerSettlementFileMonitorTest {

	@TempDir
	private Path settlementDirectory;

	@Test
	void continuesWithOtherBillersWhenPaymentResolutionIsUnavailable() throws Exception {
		BillerRepository billerRepository = mock(BillerRepository.class);
		ReconciliationService reconciliationService = mock(ReconciliationService.class);
		ApplicationEventPublisher eventPublisher = mock(ApplicationEventPublisher.class);
		LocalDate businessDate = LocalDate.of(2026, 1, 1);
		Biller firstBiller = new Biller("FIRST", "First", true);
		Biller secondBiller = new Biller("SECOND", "Second", true);
		when(billerRepository.findAllByActiveTrueOrderByNameAsc())
				.thenReturn(List.of(firstBiller, secondBiller));
		Files.writeString(settlementDirectory.resolve("FIRST-2026-01-01.csv"), "first");
		Files.writeString(settlementDirectory.resolve("SECOND-2026-01-01.csv"), "second");
		when(reconciliationService.reconcile(eq("FIRST"), eq(businessDate), any(), any()))
				.thenThrow(new PaymentResolutionUnavailableException());
		when(reconciliationService.reconcile(eq("SECOND"), eq(businessDate), any(), any()))
				.thenReturn(new ReconciliationReport(
						UUID.randomUUID(),
						"SECOND",
						businessDate,
						List.of()));

		BillerSettlementFileMonitor monitor = new BillerSettlementFileMonitor(
				billerRepository,
				reconciliationService,
				eventPublisher,
				settlementDirectory,
				Clock.fixed(Instant.parse("2026-01-02T03:00:00Z"), ZoneOffset.UTC));
		monitor.processPreviousBusinessDayFiles();

		verify(reconciliationService).reconcile(
				"FIRST",
				businessDate,
				"FIRST-2026-01-01.csv",
				"first");
		verify(reconciliationService).reconcile(
				"SECOND",
				businessDate,
				"SECOND-2026-01-01.csv",
				"second");
		verify(eventPublisher).publishEvent(any(SettlementFileAlert.class));
	}
}
