package com.paylink.payment.application;

import java.util.Optional;
import java.util.UUID;

import com.paylink.payment.domain.Payment;

/** Read-only persistence boundary for payment status queries. */
public interface PaymentReadRepository {
	Optional<Payment> findById(UUID paymentId);

	Optional<Payment> findByReference(String paymentReference);
}
