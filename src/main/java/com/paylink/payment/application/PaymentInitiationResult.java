package com.paylink.payment.application;

import java.util.Objects;
import java.util.UUID;

import com.paylink.contracts.payment.PaymentStatus;

/** Durable result returned for both a first payment initiation and its exact replays. */
public record PaymentInitiationResult(UUID paymentId, String paymentReference,
		PaymentStatus status, String rejectionReason) {
	public PaymentInitiationResult {
		Objects.requireNonNull(paymentId, "paymentId must not be null");
		if (paymentReference == null || paymentReference.isBlank()) {
			throw new IllegalArgumentException("paymentReference must not be blank");
		}
		Objects.requireNonNull(status, "status must not be null");
		if (status == PaymentStatus.REJECTED
				&& (rejectionReason == null || rejectionReason.isBlank())) {
			throw new IllegalArgumentException("rejected result must have a reason");
		}
		if (status != PaymentStatus.REJECTED && rejectionReason != null) {
			throw new IllegalArgumentException("only rejected results may have a reason");
		}
	}
}
