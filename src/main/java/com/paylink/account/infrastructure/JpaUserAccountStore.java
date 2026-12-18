package com.paylink.account.infrastructure;

import java.util.Optional;

import com.paylink.account.application.UserAccountStore;
import com.paylink.account.domain.UserAccount;
import org.springframework.stereotype.Repository;

@Repository
class JpaUserAccountStore implements UserAccountStore {
	private final UserAccountRepository repository;

	JpaUserAccountStore(UserAccountRepository repository) {
		this.repository = repository;
	}

	@Override
	public Optional<UserAccount> findByPhone(String phone) {
		return repository.findByPhone(phone).map(UserAccountEntity::toDomain);
	}

	@Override
	public Optional<UserAccount> findById(java.util.UUID accountId) {
		return repository.findById(accountId).map(UserAccountEntity::toDomain);
	}

	@Override
	public Optional<UserAccount> findForUpdate(java.util.UUID accountId) {
		return repository.findForUpdate(accountId).map(UserAccountEntity::toDomain);
	}

	@Override
	public UserAccount save(UserAccount account) {
		return repository.saveAndFlush(UserAccountEntity.from(account)).toDomain();
	}
}
