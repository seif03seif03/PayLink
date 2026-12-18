package com.paylink.wallet;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.Mockito.doAnswer;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

import java.math.BigDecimal;
import java.sql.Timestamp;
import java.time.Clock;
import java.time.Instant;
import java.util.Optional;
import java.util.UUID;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.Executors;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicInteger;

import com.paylink.contracts.common.Money;
import com.paylink.contracts.ledger.LedgerPort;
import com.paylink.contracts.ledger.LedgerQueryPort;
import com.paylink.contracts.wallet.CardAuthorizationPort;
import com.paylink.contracts.wallet.CardAuthorizationResult;
import com.paylink.contracts.wallet.WalletQueryPort;
import com.paylink.wallet.application.WalletDirectory;
import com.paylink.wallet.domain.Wallet;
import com.paylink.wallet.domain.WalletType;
import org.junit.jupiter.api.Test;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.jdbc.datasource.DataSourceTransactionManager;
import org.springframework.jdbc.datasource.DriverManagerDataSource;
import org.springframework.transaction.support.TransactionTemplate;

/** Manually selected PostgreSQL 17 locking check; set PAYLINK_TEST_POSTGRES_* and run with -Dtest. */
class PostgresWalletConcurrencyVerification {
	@Test
	void concurrentOperationsOnOneWalletSerializeAtTheDatabaseRowLock() throws Exception {
		String url = requiredEnvironment("PAYLINK_TEST_POSTGRES_URL");
		String username = requiredEnvironment("PAYLINK_TEST_POSTGRES_USER");
		String password = requiredEnvironment("PAYLINK_TEST_POSTGRES_PASSWORD");
		var dataSource = new DriverManagerDataSource(url, username, password);
		var jdbc = new JdbcTemplate(dataSource);
		UUID accountId = UUID.randomUUID();
		UUID walletId = UUID.randomUUID();
		String firstOperation = "PG-WALLET-RACE-" + UUID.randomUUID();
		String secondOperation = "PG-WALLET-RACE-" + UUID.randomUUID();
		Instant now = Instant.now();
		jdbc.update("""
				INSERT INTO user_account (user_id, phone, display_name, password_hash, account_type,
				staff_role, verification_level, account_status, blocked_until, created_at)
				VALUES (?, ?, 'Concurrency test', 'not-a-secret', 'CUSTOMER', NULL,
				'BASIC', 'ACTIVE', NULL, ?)
		""", accountId, "pg-" + accountId.toString().substring(0, 29), Timestamp.from(now));
		jdbc.update("""
				INSERT INTO wallet (wallet_id, owner_user_id, wallet_type, currency, wallet_code, created_at)
				VALUES (?, ?, 'CUSTOMER', 'EGP', NULL, ?)
				""", walletId, accountId, Timestamp.from(now));

		WalletDirectory wallets = mock(WalletDirectory.class);
		when(wallets.findByAccountId(accountId)).thenReturn(Optional.of(new Wallet(
				walletId, accountId, WalletType.CUSTOMER, "EGP", now, null)));
		WalletProvisioningAdapter provisioning = mock(WalletProvisioningAdapter.class);
		CardAuthorizationPort authorizer = mock(CardAuthorizationPort.class);
		when(authorizer.authorize(anyString(), any(), anyString()))
				.thenReturn(new CardAuthorizationResult(true, "PG-CONCURRENCY-AUTH"));
		LedgerPort ledger = mock(LedgerPort.class);
		LedgerQueryPort ledgerQueries = mock(LedgerQueryPort.class);
		WalletQueryPort walletQueries = mock(WalletQueryPort.class);
		var adapter = new PaymentWalletAdapter(jdbc, Clock.systemUTC(), provisioning, wallets,
				walletQueries, ledgerQueries, ledger, authorizer);
		AtomicInteger activePostings = new AtomicInteger();
		AtomicInteger maximumConcurrentPostings = new AtomicInteger();
		doAnswer(invocation -> {
			int active = activePostings.incrementAndGet();
			maximumConcurrentPostings.accumulateAndGet(active, Math::max);
			try {
				Thread.sleep(75);
			} finally {
				activePostings.decrementAndGet();
			}
			return null;
		}).when(ledger).post(any());

		var start = new CountDownLatch(1);
		var transaction = new TransactionTemplate(new DataSourceTransactionManager(dataSource));
		var executor = Executors.newFixedThreadPool(2);
		try {
			var first = executor.submit(() -> {
				await(start);
				transaction.executeWithoutResult(status -> adapter.topUp(accountId,
						Money.of(new BigDecimal("10.00")), "SIMULATED_APPROVED", firstOperation));
			});
			var second = executor.submit(() -> {
				await(start);
				transaction.executeWithoutResult(status -> adapter.topUp(accountId,
						Money.of(new BigDecimal("10.00")), "SIMULATED_APPROVED", secondOperation));
			});
			start.countDown();
			first.get(10, TimeUnit.SECONDS);
			second.get(10, TimeUnit.SECONDS);
			assertEquals(1, maximumConcurrentPostings.get());
			assertEquals(2, jdbc.queryForObject("SELECT COUNT(*) FROM payment_wallet_operation "
					+ "WHERE operation_id IN (?, ?)", Integer.class, firstOperation, secondOperation));
		} finally {
			executor.shutdownNow();
			jdbc.update("DELETE FROM payment_wallet_operation WHERE operation_id IN (?, ?)",
					firstOperation, secondOperation);
			jdbc.update("DELETE FROM wallet WHERE wallet_id = ?", walletId);
			jdbc.update("DELETE FROM user_account WHERE user_id = ?", accountId);
		}
	}

	private String requiredEnvironment(String name) {
		String value = System.getenv(name);
		if (value == null || value.isBlank()) {
			throw new IllegalStateException(name + " must be set for this verification");
		}
		return value;
	}

	private void await(CountDownLatch start) {
		try {
			if (!start.await(5, TimeUnit.SECONDS)) {
				throw new IllegalStateException("Concurrent test did not start");
			}
		} catch (InterruptedException exception) {
			Thread.currentThread().interrupt();
			throw new IllegalStateException("Concurrent test was interrupted", exception);
		}
	}
}
