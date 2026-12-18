package com.paylink.payment.infrastructure;

import java.time.Clock;
import java.util.Objects;
import java.util.Optional;
import java.util.UUID;
import java.util.function.Supplier;

import jakarta.persistence.EntityManager;

import org.springframework.stereotype.Repository;
import org.springframework.transaction.annotation.Transactional;

import com.paylink.payment.application.PaymentIdempotencyPort;
import com.paylink.payment.application.PaymentIdempotencyRecord;
import com.paylink.payment.application.PaymentIdempotencyResolution;
import com.paylink.payment.application.PaymentInitiationResult;

/** Durable implementation of account-scoped payment idempotency records. */
@Repository
public class PaymentIdempotencyPersistenceAdapter implements PaymentIdempotencyPort {
	private final PaymentIdempotencyRepository repository;
	private final PaymentIdempotencyLockRepository lockRepository;
	private final Clock clock;
	private final EntityManager entityManager;

	public PaymentIdempotencyPersistenceAdapter(PaymentIdempotencyRepository repository,
			PaymentIdempotencyLockRepository lockRepository, Clock clock, EntityManager entityManager) {
		this.repository = Objects.requireNonNull(repository, "repository must not be null");
		this.lockRepository = Objects.requireNonNull(lockRepository,
				"lockRepository must not be null");
		this.clock = Objects.requireNonNull(clock, "clock must not be null");
		this.entityManager = Objects.requireNonNull(entityManager, "entityManager must not be null");
	}

	@Override
	@Transactional
	public PaymentIdempotencyResolution resolve(UUID accountId, String idempotencyKey,
			String requestFingerprint, Supplier<PaymentInitiationResult> firstRequest) {
		lockRepository.createIfAbsent(accountId);
		lockRepository.lockForAccount(accountId).orElseThrow(
				() -> new IllegalStateException("Could not acquire payment idempotency lock"));
		Optional<PaymentIdempotencyEntity> existing = repository
				.findByAccountIdAndIdempotencyKey(accountId, idempotencyKey);
		if (existing.isPresent()) {
			PaymentIdempotencyRecord record = existing.get().toRecord();
			return record.requestFingerprint().equals(requestFingerprint)
					? PaymentIdempotencyResolution.result(record.result())
					: PaymentIdempotencyResolution.keyConflict();
		}
		PaymentInitiationResult result = Objects.requireNonNull(firstRequest.get(),
				"firstRequest returned no result");
		entityManager.persist(new PaymentIdempotencyEntity(accountId, idempotencyKey,
				requestFingerprint, result, clock.instant()));
		entityManager.flush();
		return PaymentIdempotencyResolution.result(result);
	}
}
