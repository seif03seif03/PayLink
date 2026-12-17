package com.paylink.fraud.domain;

import java.util.Optional;
import java.util.UUID;

import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Lock;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import jakarta.persistence.LockModeType;

/** Creates and acquires the durable per-account mutex used by velocity checks. */
public interface FraudAccountVelocityLockRepository
		extends JpaRepository<FraudAccountVelocityLock, UUID>, FraudAccountVelocityLockStore {
	@Lock(LockModeType.PESSIMISTIC_WRITE)
	@Query("SELECT lockRow FROM FraudAccountVelocityLock lockRow "
			+ "WHERE lockRow.accountId = :accountId")
	Optional<FraudAccountVelocityLock> lockForAccount(@Param("accountId") UUID accountId);
}
