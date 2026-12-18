package com.paylink.account.application;

import java.util.Optional;
import java.util.UUID;

import com.paylink.account.domain.UserAccount;

/** Account persistence boundary used by account application services. */
public interface UserAccountStore {
	Optional<UserAccount> findByPhone(String phone);

	Optional<UserAccount> findById(UUID accountId);

	Optional<UserAccount> findForUpdate(UUID accountId);

	UserAccount save(UserAccount account);
}
