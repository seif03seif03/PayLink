package com.paylink.fraud.application;

import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.util.Objects;
import java.util.UUID;

import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import com.paylink.contracts.account.AccountPort;
import com.paylink.contracts.account.AccountSnapshot;
import com.paylink.contracts.account.AccountStatus;
import com.paylink.contracts.fraud.FraudCheckRequest;
import com.paylink.contracts.fraud.FraudCheckPort;
import com.paylink.contracts.fraud.FraudDecision;
import com.paylink.fraud.domain.PaymentAttempt;
import com.paylink.fraud.domain.PaymentAttemptRepository;
import com.paylink.fraud.domain.FraudAccountVelocityLockRepository;

/** Checks the authoritative account status and durably records each first-seen attempt. */
@Service
public class PaymentAttemptService implements FraudCheckPort {
	private static final Duration VELOCITY_WINDOW = Duration.ofSeconds(60);
	private static final Duration VELOCITY_BLOCK = Duration.ofMinutes(10);
	private static final long MAX_ATTEMPTS_PER_WINDOW = 5;
	private static final String VELOCITY_LIMIT_EXCEEDED = "VELOCITY_LIMIT_EXCEEDED";

	private final AccountPort accountPort;
	private final PaymentAttemptRepository attemptRepository;
	private final FraudAccountVelocityLockRepository velocityLockRepository;
	private final Clock clock;

	public PaymentAttemptService(AccountPort accountPort,
			PaymentAttemptRepository attemptRepository,
			FraudAccountVelocityLockRepository velocityLockRepository, Clock clock) {
		this.accountPort = Objects.requireNonNull(accountPort, "accountPort must not be null");
		this.attemptRepository = Objects.requireNonNull(attemptRepository,
				"attemptRepository must not be null");
		this.velocityLockRepository = Objects.requireNonNull(velocityLockRepository,
				"velocityLockRepository must not be null");
		this.clock = Objects.requireNonNull(clock, "clock must not be null");
	}

	@Transactional
	public PaymentAttemptDecision recordFirstSeen(FraudCheckRequest request) {
		Objects.requireNonNull(request, "request must not be null");
		velocityLockRepository.createIfAbsent(request.accountId());
		velocityLockRepository.lockForAccount(request.accountId()).orElseThrow(
				() -> new IllegalStateException("Could not acquire account velocity lock"));
		Instant attemptedAt = clock.instant();
		AccountSnapshot account = Objects.requireNonNull(
				accountPort.findRequired(request.accountId()), "account port returned no account");
		if (!request.accountId().equals(account.accountId())) {
			throw new IllegalStateException("Account port returned a different account");
		}
		String rejectionReason = rejectionReason(account.status());
		if (rejectionReason == null && isVelocityLimitExceeded(request.accountId(), attemptedAt)) {
			rejectionReason = VELOCITY_LIMIT_EXCEEDED;
		}
		if (rejectionReason == null && request.idempotencyConflict()) {
			rejectionReason = "IDEMPOTENCY_KEY_CONFLICT";
		}
		PaymentAttempt attempt = new PaymentAttempt(request, attemptedAt, account.status(),
				rejectionReason);
		attemptRepository.saveAndFlush(attempt);
		if (VELOCITY_LIMIT_EXCEEDED.equals(rejectionReason)) {
			accountPort.blockUntil(request.accountId(), attemptedAt.plus(VELOCITY_BLOCK),
					rejectionReason, request.paymentAttemptId());
		}
		return new PaymentAttemptDecision(attempt.getPaymentAttemptId(), rejectionReason == null,
				rejectionReason);
	}

	@Override
	@Transactional
	public FraudDecision checkNewAttempt(FraudCheckRequest request) {
		PaymentAttemptDecision decision = recordFirstSeen(request);
		return decision.permitted() ? FraudDecision.allow() : FraudDecision.deny(
				decision.rejectionReason());
	}

	private boolean isVelocityLimitExceeded(UUID accountId, Instant attemptedAt) {
		long previousAttempts = attemptRepository.countByAccountIdAndAttemptedAtAfterAndAttemptedAtLessThanEqual(
				accountId, attemptedAt.minus(VELOCITY_WINDOW), attemptedAt);
		return previousAttempts >= MAX_ATTEMPTS_PER_WINDOW;
	}

	private String rejectionReason(AccountStatus status) {
		return switch (Objects.requireNonNull(status, "account status must not be null")) {
			case ACTIVE -> null;
			case BLOCKED -> "ACCOUNT_BLOCKED";
			case CLOSED -> "ACCOUNT_CLOSED";
		};
	}
}
