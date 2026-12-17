package com.paylink.biller.integration.jobs;

import java.time.Instant;
import java.util.UUID;

public record BillerJobRecord(
		UUID jobId,
		BillerJobType jobType,
		String billerCode,
		String paymentReference,
		int attemptNumber,
		Instant runAt,
		String payload) {
}
