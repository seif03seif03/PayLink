package com.paylink.ledger.infrastructure;

import java.math.BigDecimal;
import java.util.Objects;
import java.util.UUID;

import com.paylink.contracts.common.Money;
import com.paylink.contracts.ledger.LedgerBalance;
import com.paylink.contracts.ledger.LedgerEntryPage;
import com.paylink.contracts.ledger.LedgerEntryView;
import com.paylink.contracts.ledger.LedgerHistoryQuery;
import com.paylink.contracts.ledger.LedgerQueryPort;
import com.paylink.contracts.ledger.LedgerBucket;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Sort;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Repository;
import org.springframework.transaction.annotation.Transactional;

@Repository
class LedgerQueryAdapter implements LedgerQueryPort {
	private final LedgerEntryRepository entryRepository;
	private final JdbcTemplate jdbc;

	LedgerQueryAdapter(LedgerEntryRepository entryRepository, JdbcTemplate jdbc) {
		this.entryRepository = entryRepository;
		this.jdbc = jdbc;
	}

	@Override
	@Transactional(readOnly = true)
	public LedgerBalance balanceOf(UUID walletId) {
		Objects.requireNonNull(walletId, "walletId must not be null");
		return jdbc.queryForObject("""
				SELECT COALESCE(SUM(CASE WHEN bucket = 'AVAILABLE' THEN signed_amount ELSE 0 END), 0),
				       COALESCE(SUM(CASE WHEN bucket = 'HELD' THEN signed_amount ELSE 0 END), 0)
				FROM ledger_entry WHERE wallet_id = ?
				""", (row, number) -> new LedgerBalance(walletId,
						Money.of(nonNegative(row.getBigDecimal(1), walletId, "AVAILABLE")),
						Money.of(nonNegative(row.getBigDecimal(2), walletId, "HELD"))), walletId);
	}

	@Override
	@Transactional(readOnly = true)
	public Money balanceOfPayment(UUID walletId, UUID paymentId, LedgerBucket bucket) {
		Objects.requireNonNull(walletId, "walletId must not be null");
		Objects.requireNonNull(paymentId, "paymentId must not be null");
		Objects.requireNonNull(bucket, "bucket must not be null");
		BigDecimal balance = jdbc.queryForObject("""
				SELECT COALESCE(SUM(signed_amount), 0) FROM ledger_entry
				WHERE wallet_id = ? AND payment_id = ? AND bucket = ?
				""", BigDecimal.class, walletId, paymentId, bucket.name());
		if (balance == null) {
			balance = BigDecimal.ZERO;
		}
		if (balance.signum() < 0) {
			throw new IllegalStateException("Payment ledger balance is negative");
		}
		return Money.of(balance);
	}

	@Override
	@Transactional(readOnly = true)
	public LedgerEntryPage history(LedgerHistoryQuery query) {
		Objects.requireNonNull(query, "query must not be null");
		var pageable = PageRequest.of(query.page(), query.size(), Sort.by(
				Sort.Order.desc("createdAt"), Sort.Order.desc("id")));
		var result = entryRepository.findByWalletId(query.walletId(), pageable);
		var entries = result.getContent().stream().map(LedgerEntryEntity::toDomain)
				.map(entry -> new LedgerEntryView(entry.id(), entry.walletId(), entry.paymentId(),
						entry.holdId(), entry.bucket(), entry.signedAmount(), entry.type(),
						entry.createdAt(), entry.operationId(), entry.reversalOfEntryId())).toList();
		return new LedgerEntryPage(entries, query.page(), query.size(), result.getTotalElements());
	}

	private BigDecimal nonNegative(BigDecimal balance, UUID walletId, String bucket) {
		if (balance == null) {
			return BigDecimal.ZERO;
		}
		if (balance.signum() < 0) {
			throw new IllegalStateException("Ledger balance is negative for wallet " + walletId
					+ " in " + bucket);
		}
		return balance;
	}
}
