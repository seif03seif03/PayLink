package com.paylink.account.application;

import java.time.Clock;
import java.time.Instant;
import java.util.Objects;
import java.util.UUID;

import com.paylink.account.domain.UserAccount;
import com.paylink.contracts.account.AccountType;
import com.paylink.contracts.account.AccountSnapshot;
import com.paylink.contracts.account.AccountStatus;
import com.paylink.contracts.audit.AuditPort;
import com.paylink.contracts.audit.AuditRecordCommand;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
public class AccountStatusService {
	private final UserAccountStore accounts;
	private final AuditPort audit;
	private final Clock clock;

	public AccountStatusService(UserAccountStore accounts, AuditPort audit, Clock clock) {
		this.accounts = accounts;
		this.audit = audit;
		this.clock = clock;
	}

	@Transactional(readOnly = true)
	public AccountSnapshot findRequired(UUID accountId) {
		Objects.requireNonNull(accountId, "accountId must not be null");
		UserAccount account = accounts.findById(accountId)
				.orElseThrow(() -> new AccountNotFoundException(accountId));
		AccountStatus status = account.effectiveStatus(clock.instant());
		return new AccountSnapshot(account.id(), AccountType.valueOf(account.type().name()), status,
				account.verificationLevel(), status == AccountStatus.BLOCKED ? account.blockedUntil() : null);
	}

	@Transactional
	public void blockUntil(UUID accountId, Instant blockedUntil, String reason, String operationId) {
		changeBlock(accountId, blockedUntil, reason, operationId, null);
	}

	@Transactional
	public void blockBySupport(UUID accountId, Instant blockedUntil, String reason,
			String operationId, UUID supportAccountId) {
		Objects.requireNonNull(supportAccountId, "supportAccountId must not be null");
		changeBlock(accountId, blockedUntil, reason, operationId, supportAccountId);
	}

	@Transactional
	public void unblockBySupport(UUID accountId, String reason, String operationId,
			UUID supportAccountId) {
		requireReasonAndOperation(reason, operationId);
		Objects.requireNonNull(supportAccountId, "supportAccountId must not be null");
		UserAccount account = lockAccount(accountId);
		Instant now = clock.instant();
		if (account.status() == AccountStatus.CLOSED) {
			throw new AccountStatusConflictException("Closed accounts cannot be unblocked");
		}
		if (account.effectiveStatus(now) == AccountStatus.ACTIVE) {
			return;
		}
		accounts.save(account.unblock());
		audit.record(new AuditRecordCommand(supportAccountId, null, "ACCOUNT_UNBLOCKED",
				reason, now, operationId));
	}

	private void changeBlock(UUID accountId, Instant blockedUntil, String reason,
			String operationId, UUID actorAccountId) {
		requireReasonAndOperation(reason, operationId);
		Instant now = clock.instant();
		if (blockedUntil != null && !blockedUntil.isAfter(now)) {
			throw new IllegalArgumentException("blockedUntil must be in the future");
		}
		UserAccount account = lockAccount(accountId);
		if (account.status() == AccountStatus.CLOSED) {
			throw new AccountStatusConflictException("Closed accounts cannot be blocked");
		}
		if (account.effectiveStatus(now) == AccountStatus.BLOCKED) {
			return;
		}
		accounts.save(account.blockUntil(blockedUntil));
		audit.record(new AuditRecordCommand(actorAccountId, null, "ACCOUNT_BLOCKED",
				reason, now, operationId));
	}

	private UserAccount lockAccount(UUID accountId) {
		Objects.requireNonNull(accountId, "accountId must not be null");
		return accounts.findForUpdate(accountId)
				.orElseThrow(() -> new AccountNotFoundException(accountId));
	}

	private void requireReasonAndOperation(String reason, String operationId) {
		if (reason == null || reason.isBlank() || reason.length() > 1000) {
			throw new IllegalArgumentException("reason must be nonblank and at most 1000 characters");
		}
		if (operationId == null || operationId.isBlank() || operationId.length() > 200) {
			throw new IllegalArgumentException("operationId must be nonblank and at most 200 characters");
		}
	}
}
