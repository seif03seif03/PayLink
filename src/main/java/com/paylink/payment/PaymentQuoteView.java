package com.paylink.payment;

import java.math.BigDecimal;
import java.time.Instant;
import java.util.UUID;

public record PaymentQuoteView(
		UUID quoteId,
		String billerCode,
		String billerReference,
		BigDecimal billAmount,
		BigDecimal feeAmount,
		BigDecimal totalAmount,
		Instant expiresAt) {
}
