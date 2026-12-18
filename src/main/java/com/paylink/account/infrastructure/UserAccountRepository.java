package com.paylink.account.infrastructure;

import java.util.Optional;
import java.util.UUID;

import org.springframework.data.repository.Repository;
import org.springframework.data.jpa.repository.Lock;
import jakarta.persistence.LockModeType;
import org.springframework.data.repository.query.Param;

interface UserAccountRepository extends Repository<UserAccountEntity, UUID> {

	UserAccountEntity save(UserAccountEntity account);

	UserAccountEntity saveAndFlush(UserAccountEntity account);

	Optional<UserAccountEntity> findById(UUID id);

	@Lock(LockModeType.PESSIMISTIC_WRITE)
	@org.springframework.data.jpa.repository.Query("select account from UserAccountEntity account where account.id = :id")
	Optional<UserAccountEntity> findForUpdate(@Param("id") UUID id);

	Optional<UserAccountEntity> findByPhone(String phone);
}
