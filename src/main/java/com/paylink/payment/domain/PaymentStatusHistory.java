package com.paylink.payment.domain;

import java.time.Instant;

import com.paylink.contracts.payment.PaymentStatus;

public record PaymentStatusHistory(PaymentStatus from, PaymentStatus to, String reason,
		Instant changedAt) {
}
