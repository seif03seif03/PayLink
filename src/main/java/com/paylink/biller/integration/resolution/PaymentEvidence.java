package com.paylink.biller.integration.resolution;

import java.math.BigDecimal;

public record PaymentEvidence(
		String paymentReference,
		String billerCode,
		String status,
		BigDecimal billAmount) {
}
