package com.paylink.account.infrastructure;

import java.util.List;
import java.util.Optional;
import java.util.UUID;

import jakarta.persistence.LockModeType;
import com.paylink.account.domain.VerificationRequestStatus;
import org.springframework.data.jpa.repository.Lock;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;
import org.springframework.data.repository.Repository;

interface VerificationRequestRepository extends Repository<VerificationRequestEntity, UUID> {
	VerificationRequestEntity saveAndFlush(VerificationRequestEntity request);

	@Lock(LockModeType.PESSIMISTIC_WRITE)
	@Query("select request from VerificationRequestEntity request where request.id = :id")
	Optional<VerificationRequestEntity> findById(@Param("id") UUID id);

	Optional<VerificationRequestEntity> findFirstByAccountIdAndStatusOrderBySubmittedAtDesc(
			UUID accountId, VerificationRequestStatus status);

	List<VerificationRequestEntity> findByStatusOrderBySubmittedAtAsc(
			VerificationRequestStatus status);
}
