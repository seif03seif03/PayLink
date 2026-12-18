package com.paylink.account.infrastructure;

import java.time.Instant;
import java.util.UUID;

import com.paylink.account.application.AccountStatusService;
import com.paylink.contracts.account.AccountPort;
import com.paylink.contracts.account.AccountSnapshot;
import org.springframework.stereotype.Component;

/** Accounts-owned implementation of the shared status and temporary block contract. */
@Component
public class AccountPortAdapter implements AccountPort {
	private final AccountStatusService status;

	public AccountPortAdapter(AccountStatusService status) {
		this.status = status;
	}

	@Override
	public AccountSnapshot findRequired(UUID accountId) {
		return status.findRequired(accountId);
	}

	@Override
	public void blockUntil(UUID accountId, Instant blockedUntil, String reason, String operationId) {
		status.blockUntil(accountId, blockedUntil, reason, operationId);
	}
}
