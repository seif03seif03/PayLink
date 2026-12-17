package com.paylink.biller.reconciliation;

import java.time.LocalDate;
import java.util.List;
import java.util.UUID;

public record ReconciliationReport(
		UUID batchId,
		String billerCode,
		LocalDate businessDate,
		List<ReconciliationLineResult> lines) {

	public ReconciliationReport {
		lines = List.copyOf(lines);
	}

	public long supportReviewCount() {
		return lines.stream().filter(line -> "SUPPORT_REVIEW".equals(line.result())).count();
	}
}
