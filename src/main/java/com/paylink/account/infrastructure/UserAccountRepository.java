package com.paylink.account.infrastructure;

import java.util.Optional;
import java.util.UUID;

import org.springframework.data.repository.Repository;

interface UserAccountRepository extends Repository<UserAccountEntity, UUID> {

	UserAccountEntity save(UserAccountEntity account);

	UserAccountEntity saveAndFlush(UserAccountEntity account);

	Optional<UserAccountEntity> findById(UUID id);

	Optional<UserAccountEntity> findByPhone(String phone);
}
