package com.paylink.payment.application;

import java.util.Objects;
import java.util.Optional;
import java.util.UUID;

import org.springframework.stereotype.Service;

import com.paylink.payment.domain.Payment;

/** Read-only use case for retrieving a payment's current status and immutable transition history. */
@Service
public final class PaymentQueryService {

	private final PaymentReadRepository paymentReadRepository;

	public PaymentQueryService(PaymentReadRepository paymentReadRepository) {
		this.paymentReadRepository = Objects.requireNonNull(paymentReadRepository,
				"paymentReadRepository must not be null");
	}

	public Optional<PaymentStatusView> findById(UUID paymentId) {
		Objects.requireNonNull(paymentId, "paymentId must not be null");
		return paymentReadRepository.findById(paymentId).map(PaymentQueryService::toView);
	}

	public Optional<PaymentStatusView> findByReference(String paymentReference) {
		if (paymentReference == null || paymentReference.isBlank()) {
			throw new IllegalArgumentException("paymentReference must not be blank");
		}
		return paymentReadRepository.findByReference(paymentReference).map(PaymentQueryService::toView);
	}

	private static PaymentStatusView toView(Payment payment) {
		return new PaymentStatusView(payment.id(), payment.reference(), payment.status(),
				payment.statusHistory());
	}
}
