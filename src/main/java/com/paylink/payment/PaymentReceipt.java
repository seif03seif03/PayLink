package com.paylink.payment;

import java.math.BigDecimal;

public record PaymentReceipt(String paymentReference, String status, BigDecimal billAmount,
		BigDecimal feeAmount, BigDecimal totalAmount) {
}
