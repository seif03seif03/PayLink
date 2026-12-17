package com.paylink.payment.infrastructure;

import java.util.Optional;
import java.util.UUID;

import org.springframework.data.jpa.repository.JpaRepository;

public interface PaymentIdempotencyRepository extends JpaRepository<PaymentIdempotencyEntity, UUID> {
	Optional<PaymentIdempotencyEntity> findByAccountIdAndIdempotencyKey(UUID accountId,
			String idempotencyKey);
}
