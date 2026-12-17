package com.paylink.payment.domain;

import java.util.Optional;
import java.util.UUID;

import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Lock;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import jakarta.persistence.LockModeType;

public interface DailyPaymentLimitLockRepository
		extends JpaRepository<DailyPaymentLimitLock, UUID>, DailyPaymentLimitLockStore {
	@Lock(LockModeType.PESSIMISTIC_WRITE)
	@Query("SELECT lockRow FROM DailyPaymentLimitLock lockRow "
			+ "WHERE lockRow.accountId = :accountId")
	Optional<DailyPaymentLimitLock> lockForAccount(@Param("accountId") UUID accountId);
}
