package com.paylink.account.application;

import java.time.Clock;
import java.util.List;
import java.util.Objects;
import java.util.UUID;

import com.paylink.account.domain.AccountType;
import com.paylink.account.domain.UserAccount;
import com.paylink.account.domain.VerificationRequest;
import com.paylink.account.domain.VerificationRequestStatus;
import com.paylink.contracts.account.AccountStatus;
import com.paylink.contracts.account.VerificationLevel;
import com.paylink.contracts.audit.AuditPort;
import com.paylink.contracts.audit.AuditRecordCommand;
import com.paylink.contracts.notification.NotificationRequestedEvent;
import org.springframework.context.ApplicationEventPublisher;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
public class AccountVerificationService {
	private final UserAccountStore accounts;
	private final AccountVerificationStore requests;
	private final AuditPort audit;
	private final Clock clock;
	private final ApplicationEventPublisher events;

	public AccountVerificationService(UserAccountStore accounts, AccountVerificationStore requests,
			AuditPort audit, Clock clock, ApplicationEventPublisher events) {
		this.accounts = accounts;
		this.requests = requests;
		this.audit = audit;
		this.clock = clock;
		this.events = events;
	}

	@Transactional
	public VerificationRequest requestVerification(UUID accountId, String simulatedId) {
		Objects.requireNonNull(accountId, "accountId must not be null");
		UserAccount account = accounts.findForUpdate(accountId)
				.orElseThrow(() -> new AccountNotFoundException(accountId));
		if (account.type() != AccountType.CUSTOMER || account.status() != AccountStatus.ACTIVE
				|| account.verificationLevel() != VerificationLevel.BASIC) {
			throw new InvalidVerificationRequestException(
					"Only active BASIC customer accounts can request verification");
		}
		if (requests.findPendingByAccountId(accountId).isPresent()) {
			throw new ExistingVerificationRequestException();
		}
		VerificationRequest request = VerificationRequest.submit(UUID.randomUUID(), accountId,
				simulatedId, clock.instant());
		return requests.save(request);
	}

	@Transactional
	public void decideVerification(UUID requestId, UUID adminId, boolean approve, String reason) {
		Objects.requireNonNull(adminId, "adminId must not be null");
		if (reason == null || reason.isBlank() || reason.length() > 1000) {
			throw new IllegalArgumentException("decision reason must be nonblank and at most 1000 characters");
		}
		VerificationRequest request = requests.findById(requestId)
				.orElseThrow(() -> new VerificationRequestNotFoundException(requestId));
		if (request.status() != VerificationRequestStatus.PENDING) {
			throw new InvalidVerificationRequestException("Verification request has already been decided");
		}
		VerificationRequestStatus decision = approve
				? VerificationRequestStatus.APPROVED : VerificationRequestStatus.REJECTED;
		if (approve) {
			UserAccount account = accounts.findForUpdate(request.accountId())
					.orElseThrow(() -> new AccountNotFoundException(request.accountId()));
			try {
				accounts.save(account.markVerified());
			} catch (IllegalStateException exception) {
				throw new InvalidVerificationRequestException(exception.getMessage());
			}
		}
		VerificationRequest decided = requests.save(request.decide(decision, adminId, reason, clock.instant()));
		String action = approve ? "ACCOUNT_VERIFICATION_APPROVED" : "ACCOUNT_VERIFICATION_REJECTED";
		audit.record(new AuditRecordCommand(adminId, null, action, reason, decided.decidedAt(),
				"account-verification:" + decided.id() + ":decision"));
		if (!approve) {
			events.publishEvent(new NotificationRequestedEvent(decided.id(), decided.accountId(),
					"ACCOUNT_VERIFICATION_REJECTED",
					"Your verification request was rejected: " + reason, decided.decidedAt()));
		}
	}

	@Transactional
	public UserAccount updateDisplayName(UUID accountId, String displayName) {
		Objects.requireNonNull(accountId, "accountId must not be null");
		UserAccount account = accounts.findForUpdate(accountId)
				.orElseThrow(() -> new AccountNotFoundException(accountId));
		return accounts.save(account.updateDisplayName(displayName));
	}

	@Transactional(readOnly = true)
	public List<VerificationRequest> pendingRequests() {
		return requests.findPending();
	}
}
