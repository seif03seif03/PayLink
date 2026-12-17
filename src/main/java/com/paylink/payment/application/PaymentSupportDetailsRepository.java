package com.paylink.payment.application;

import java.util.Optional;
import java.util.UUID;

public interface PaymentSupportDetailsRepository {
	Optional<PaymentSupportDetails> findByPaymentId(UUID paymentId);
}
