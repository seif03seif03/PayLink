package com.paylink.biller.reconciliation;

import java.time.LocalDate;

public record SettlementFileAlert(
		String billerCode,
		LocalDate businessDate,
		String fileName,
		String reason) {
}
