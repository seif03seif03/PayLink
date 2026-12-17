package com.paylink.payment.infrastructure;

import java.util.Objects;

import jakarta.persistence.EntityManager;

import org.springframework.stereotype.Repository;
import org.springframework.transaction.annotation.Transactional;

import com.paylink.contracts.payment.QuoteConsumptionCommand;
import com.paylink.contracts.payment.QuoteConsumptionException;
import com.paylink.contracts.payment.QuoteConsumptionException.Reason;
import com.paylink.contracts.payment.QuotePort;
import com.paylink.contracts.payment.QuoteSnapshot;

/** Stores inquiry snapshots and consumes each one atomically for one matching payment. */
@Repository
public class QuotePersistenceAdapter implements QuotePort {
	private final QuoteSnapshotRepository repository;
	private final EntityManager entityManager;

	public QuotePersistenceAdapter(QuoteSnapshotRepository repository, EntityManager entityManager) {
		this.repository = Objects.requireNonNull(repository, "repository must not be null");
		this.entityManager = Objects.requireNonNull(entityManager);
	}

	@Override
	@Transactional
	public void save(QuoteSnapshot quote) {
		// A merge on an assigned UUID would reset an existing quote's consumption markers.
		entityManager.persist(QuoteSnapshotEntity.from(Objects.requireNonNull(quote, "quote must not be null")));
		entityManager.flush();
	}

	@Override
	@Transactional
	public QuoteSnapshot consume(QuoteConsumptionCommand command) {
		Objects.requireNonNull(command, "command must not be null");
		QuoteSnapshotEntity stored = repository.findByQuoteIdForUpdate(command.quoteId())
				.orElseThrow(() -> new QuoteConsumptionException(Reason.NOT_FOUND));
		QuoteSnapshot snapshot = stored.toSnapshot();
		if (!snapshot.accountId().equals(command.accountId())) {
			throw new QuoteConsumptionException(Reason.NOT_FOUND);
		}
		if (!Objects.equals(snapshot.agentAccountId(), command.agentAccountId())) {
			throw new QuoteConsumptionException(Reason.DETAILS_MISMATCH);
		}
		if (stored.isConsumed()) {
			throw new QuoteConsumptionException(Reason.ALREADY_CONSUMED);
		}
		if (!command.consumedAt().isBefore(snapshot.expiresAt())) {
			throw new QuoteConsumptionException(Reason.EXPIRED);
		}
		if (!snapshot.billerCode().equals(command.billerCode())
				|| !snapshot.serviceCode().equals(command.serviceCode())
				|| !snapshot.customerInputFingerprint().equals(command.customerInputFingerprint())) {
			throw new QuoteConsumptionException(Reason.DETAILS_MISMATCH);
		}
		stored.markConsumed(command.paymentId(), command.consumedAt());
		repository.flush();
		return snapshot;
	}
}
