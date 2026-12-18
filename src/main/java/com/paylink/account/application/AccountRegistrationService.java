package com.paylink.account.application;

import java.time.Clock;
import java.time.Instant;
import java.util.UUID;

import com.paylink.account.domain.AccountType;
import com.paylink.account.domain.UserAccount;
import com.paylink.contracts.audit.AuditPort;
import com.paylink.contracts.audit.AuditRecordCommand;
import com.paylink.contracts.wallet.WalletProvisioningPort;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
public class AccountRegistrationService {
	private final UserAccountStore accounts;
	private final WalletProvisioningPort wallets;
	private final AuditPort audit;
	private final PasswordEncoder passwords;
	private final Clock clock;

	public AccountRegistrationService(UserAccountStore accounts, WalletProvisioningPort wallets,
			AuditPort audit, PasswordEncoder passwords, Clock clock) {
		this.accounts = accounts;
		this.wallets = wallets;
		this.audit = audit;
		this.passwords = passwords;
		this.clock = clock;
	}

	@Transactional
	public UUID registerCustomer(RegisterCustomerCommand command) {
		if (command == null) {
			throw new IllegalArgumentException("registration command must not be null");
		}
		if (accounts.findByPhone(command.phone()).isPresent()) {
			throw new DuplicateAccountPhoneException();
		}
		UUID accountId = UUID.randomUUID();
		Instant registeredAt = clock.instant();
		UserAccount account = UserAccount.register(accountId, command.phone(), command.displayName(),
				passwords.encode(command.password()), AccountType.CUSTOMER, registeredAt);
		accounts.save(account);
		wallets.openWallet(accountId);
		audit.record(new AuditRecordCommand(accountId, null, "ACCOUNT_REGISTERED",
				"Customer account registered", registeredAt, "account-registration:" + accountId));
		return accountId;
	}
}
