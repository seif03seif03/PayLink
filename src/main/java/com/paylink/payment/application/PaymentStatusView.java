package com.paylink.payment.application;

import java.util.List;
import java.util.Objects;
import java.util.UUID;

import com.paylink.contracts.payment.PaymentStatus;
import com.paylink.payment.domain.PaymentStatusHistory;

/** Immutable read model returned by payment status queries. */
public record PaymentStatusView(UUID paymentId, String paymentReference, PaymentStatus status,
		List<PaymentStatusHistory> history) {
	public PaymentStatusView {
		Objects.requireNonNull(paymentId, "paymentId must not be null");
		if (paymentReference == null || paymentReference.isBlank()) {
			throw new IllegalArgumentException("paymentReference must not be blank");
		}
		Objects.requireNonNull(status, "status must not be null");
		history = List.copyOf(history);
	}
}
