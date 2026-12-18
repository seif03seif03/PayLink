package com.paylink.biller.reconciliation;

import com.paylink.catalog.domain.Biller;
import com.paylink.catalog.domain.BillerRepository;
import com.paylink.biller.integration.callback.PaymentResolutionUnavailableException;
import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.time.Clock;
import java.time.LocalDate;
import java.time.ZoneId;
import java.util.Locale;

import org.springframework.dao.DataAccessException;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.context.ApplicationEventPublisher;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;

@Component
@ConditionalOnProperty(name = "paylink.reconciliation.schedule-enabled", havingValue = "true")
public class BillerSettlementFileMonitor {

	private static final Logger LOGGER =
			LoggerFactory.getLogger(BillerSettlementFileMonitor.class);
	private static final ZoneId BUSINESS_ZONE = ZoneId.of("Africa/Cairo");

	private final BillerRepository billerRepository;
	private final ReconciliationService reconciliationService;
	private final ApplicationEventPublisher eventPublisher;
	private final Path settlementDirectory;
	private final Clock clock;

	public BillerSettlementFileMonitor(
			BillerRepository billerRepository,
			ReconciliationService reconciliationService,
			ApplicationEventPublisher eventPublisher,
			@Value("${paylink.reconciliation.directory:./settlements}") Path settlementDirectory,
			Clock clock) {
		this.billerRepository = billerRepository;
		this.reconciliationService = reconciliationService;
		this.eventPublisher = eventPublisher;
		this.settlementDirectory = settlementDirectory;
		this.clock = clock;
	}

	@Scheduled(
			cron = "${paylink.reconciliation.cron:0 0 2 * * *}",
			zone = "Africa/Cairo")
	public void processPreviousBusinessDayFiles() {
		LocalDate businessDate = LocalDate.now(clock.withZone(BUSINESS_ZONE)).minusDays(1);
		for (Biller biller : billerRepository.findAllByActiveTrueOrderByNameAsc()) {
			processFileFor(biller, businessDate);
		}
	}

	private void processFileFor(Biller biller, LocalDate businessDate) {
		String fileName = biller.getCode().toUpperCase(Locale.ROOT) + "-"
				+ businessDate + ".csv";
		Path file = settlementDirectory.resolve(fileName).normalize();
		if (!file.startsWith(settlementDirectory.normalize())) {
			throw new IllegalStateException("Settlement file path escaped its configured directory");
		}
		if (!Files.isRegularFile(file)) {
			publishAlert(biller.getCode(), businessDate, fileName, "Settlement file is missing");
			return;
		}
		try {
			reconciliationService.reconcile(
					biller.getCode(),
					businessDate,
					fileName,
					Files.readString(file));
		} catch (IOException exception) {
			publishAlert(biller.getCode(), businessDate, fileName, "Settlement file could not be read");
			LOGGER.error("Could not read settlement file {}", file, exception);
		} catch (MalformedSettlementFileException exception) {
			publishAlert(biller.getCode(), businessDate, fileName, exception.getMessage());
			LOGGER.error("Settlement file {} is malformed: {}", file, exception.getMessage());
		} catch (DuplicateSettlementFileException exception) {
			LOGGER.info("Settlement file {} was already reconciled", file);
		} catch (PaymentResolutionUnavailableException exception) {
			publishAlert(
					biller.getCode(),
					businessDate,
					fileName,
					"Payment Processing resolution port is not available");
		} catch (DataAccessException | IllegalArgumentException | IllegalStateException exception) {
			publishAlert(
					biller.getCode(),
					businessDate,
					fileName,
					"Settlement processing failed: " + exception.getClass().getSimpleName());
			LOGGER.error("Could not reconcile settlement file {}", file, exception);
		}
	}

	private void publishAlert(
			String billerCode,
			LocalDate businessDate,
			String fileName,
			String reason) {
		LOGGER.error("Settlement alert for {} on {}: {}", billerCode, businessDate, reason);
		eventPublisher.publishEvent(
				new SettlementFileAlert(billerCode, businessDate, fileName, reason));
	}
}
