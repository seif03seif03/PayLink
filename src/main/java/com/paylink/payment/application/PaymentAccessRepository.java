package com.paylink.payment.application;

import java.util.Optional;
import java.util.UUID;

public interface PaymentAccessRepository {
	Optional<PaymentScope> findScope(UUID paymentId);
}
