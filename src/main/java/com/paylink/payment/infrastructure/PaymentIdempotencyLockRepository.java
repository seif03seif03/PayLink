package com.paylink.payment.infrastructure;

import java.util.Optional;
import java.util.UUID;

import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Lock;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import jakarta.persistence.LockModeType;

public interface PaymentIdempotencyLockRepository extends JpaRepository<PaymentIdempotencyLock, UUID>,
		PaymentIdempotencyLockStore {
	@Lock(LockModeType.PESSIMISTIC_WRITE)
	@Query("select lockRow from PaymentIdempotencyLock lockRow where lockRow.accountId = :accountId")
	Optional<PaymentIdempotencyLock> lockForAccount(@Param("accountId") UUID accountId);
}
