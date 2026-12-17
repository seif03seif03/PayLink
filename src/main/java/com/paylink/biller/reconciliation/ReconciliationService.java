package com.paylink.biller.reconciliation;

import com.paylink.biller.integration.ProviderOutcomeType;
import com.paylink.biller.integration.callback.PaymentResolutionUnavailableException;
import com.paylink.biller.integration.resolution.PaymentEvidence;
import com.paylink.biller.integration.resolution.PaymentResolution;
import com.paylink.biller.integration.resolution.PaymentResolutionPort;
import com.paylink.biller.integration.resolution.ResolutionSource;
import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.time.Clock;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Locale;
import java.util.Objects;
import java.util.Set;
import java.util.UUID;

import org.springframework.beans.factory.ObjectProvider;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
public class ReconciliationService {

	private final SettlementFileParser fileParser;
	private final ReconciliationRepository reconciliationRepository;
	private final ObjectProvider<PaymentResolutionPort> paymentResolutionProvider;
	private final Clock clock;

	public ReconciliationService(
			SettlementFileParser fileParser,
			ReconciliationRepository reconciliationRepository,
			ObjectProvider<PaymentResolutionPort> paymentResolutionProvider,
			Clock clock) {
		this.fileParser = fileParser;
		this.reconciliationRepository = reconciliationRepository;
		this.paymentResolutionProvider = paymentResolutionProvider;
		this.clock = clock;
	}

	@Transactional
	public ReconciliationReport reconcile(
			String billerCode,
			LocalDate businessDate,
			String fileName,
			String fileContent) {
		String normalizedBillerCode = normalizeText(billerCode, "billerCode")
				.toUpperCase(Locale.ROOT);
		Objects.requireNonNull(businessDate, "businessDate must not be null");
		String normalizedFileName = normalizeText(fileName, "fileName");
		List<SettlementRow> rows = fileParser.parse(fileContent);
		PaymentResolutionPort paymentResolution = paymentResolutionProvider.getIfAvailable();
		if (paymentResolution == null) {
			throw new PaymentResolutionUnavailableException();
		}

		UUID batchId = UUID.randomUUID();
		String fileHash = sha256(fileContent);
		if (!reconciliationRepository.createBatch(
				batchId,
				normalizedBillerCode,
				businessDate,
				normalizedFileName,
				fileHash,
				clock.instant())) {
			throw new DuplicateSettlementFileException();
		}

		List<ReconciliationLineResult> results = new ArrayList<>();
		Set<String> includedReferences = new HashSet<>();
		for (SettlementRow row : rows) {
			includedReferences.add(row.paymentReference());
			PaymentEvidence evidence = paymentResolution.findByReference(row.paymentReference())
					.orElse(null);
			ReconciliationLineResult result = reconcileRow(
					batchId,
					normalizedBillerCode,
					row,
					evidence,
					paymentResolution);
			results.add(result);
		}

		List<PaymentEvidence> unknownPayments =
				paymentResolution.findUnknownByBillerAndDate(normalizedBillerCode, businessDate);
		for (PaymentEvidence evidence : unknownPayments) {
			if (!includedReferences.contains(evidence.paymentReference())) {
				results.add(new ReconciliationLineResult(
						evidence.paymentReference(),
						null,
						evidence.billAmount(),
						null,
						"SUPPORT_REVIEW",
						"Unknown payment is absent from the settlement file"));
			}
		}

		for (int index = 0; index < results.size(); index++) {
			reconciliationRepository.addLine(
					UUID.randomUUID(),
					batchId,
					index + 1,
					results.get(index));
		}
		boolean hasDiscrepancies = results.stream()
				.anyMatch(result -> "SUPPORT_REVIEW".equals(result.result()));
		reconciliationRepository.completeBatch(batchId, hasDiscrepancies);
		return new ReconciliationReport(
				batchId,
				normalizedBillerCode,
				businessDate,
				results);
	}

	@Transactional(readOnly = true)
	public ReconciliationReport getReport(UUID batchId) {
		return reconciliationRepository.findReport(batchId)
				.orElseThrow(() -> new ReconciliationNotFoundException(batchId));
	}

	private ReconciliationLineResult reconcileRow(
			UUID batchId,
			String billerCode,
			SettlementRow row,
			PaymentEvidence evidence,
			PaymentResolutionPort paymentResolution) {
		if (evidence == null) {
			return line(row, "SUPPORT_REVIEW", "Settlement reference has no matching PayLink payment");
		}
		if (!billerCode.equalsIgnoreCase(evidence.billerCode())) {
			return line(row, "SUPPORT_REVIEW", "Payment belongs to a different biller");
		}
		if (evidence.billAmount() == null
				|| evidence.billAmount().compareTo(row.billAmount()) != 0) {
			return line(row, "SUPPORT_REVIEW", "Settlement amount differs from the PayLink bill amount");
		}

		String paymentStatus = evidence.status() == null
				? "" : evidence.status().trim().toUpperCase(Locale.ROOT);
		if ("UNKNOWN".equals(paymentStatus)) {
			return resolveUnknown(batchId, row, paymentResolution);
		}
		if ("COMPLETED".equals(paymentStatus) && row.status() == SettlementStatus.SETTLED) {
			return line(row, "MATCHED", null);
		}
		if (("FAILED".equals(paymentStatus) || "REFUNDED".equals(paymentStatus))
				&& row.status() != SettlementStatus.SETTLED) {
			return line(row, "MATCHED", null);
		}
		return line(row, "SUPPORT_REVIEW", "PayLink and settlement statuses do not agree");
	}

	private ReconciliationLineResult resolveUnknown(
			UUID batchId,
			SettlementRow row,
			PaymentResolutionPort paymentResolution) {
		ProviderOutcomeType outcome;
		String result;
		String message;
		switch (row.status()) {
			case SETTLED -> {
				outcome = ProviderOutcomeType.COMPLETED;
				result = "RESOLVED_COMPLETED";
				message = "Settlement confirms payment completion";
			}
			case REFUSED, NOT_RECEIVED -> {
				outcome = ProviderOutcomeType.FAILED;
				result = "RESOLVED_FAILED";
				message = "Settlement provides definitive no-payment evidence";
			}
			default -> throw new IllegalStateException("Unsupported settlement status");
		}
		paymentResolution.resolve(new PaymentResolution(
				"RECON-" + batchId + "-" + row.paymentReference(),
				row.paymentReference(),
				outcome,
				row.billAmount(),
				ResolutionSource.RECONCILIATION,
				message));
		return line(row, result, null);
	}

	private ReconciliationLineResult line(
			SettlementRow row,
			String result,
			String differenceReason) {
		return new ReconciliationLineResult(
				row.paymentReference(),
				row.billerReference(),
				row.billAmount(),
				row.status(),
				result,
				differenceReason);
	}

	private String normalizeText(String value, String name) {
		if (value == null || value.isBlank()) {
			throw new IllegalArgumentException(name + " must not be blank");
		}
		return value.trim();
	}

	private String sha256(String content) {
		try {
			byte[] digest = MessageDigest.getInstance("SHA-256")
					.digest(content.getBytes(StandardCharsets.UTF_8));
			return java.util.HexFormat.of().formatHex(digest);
		} catch (NoSuchAlgorithmException exception) {
			throw new IllegalStateException("SHA-256 is not available", exception);
		}
	}
}
