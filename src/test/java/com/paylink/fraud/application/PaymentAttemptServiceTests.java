package com.paylink.fraud.application;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.inOrder;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import java.math.BigDecimal;
import java.time.Clock;
import java.time.Instant;
import java.time.ZoneOffset;
import java.util.Optional;
import java.util.UUID;

import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;
import org.mockito.InOrder;

import com.paylink.contracts.account.AccountPort;
import com.paylink.contracts.account.AccountSnapshot;
import com.paylink.contracts.account.AccountStatus;
import com.paylink.contracts.account.AccountType;
import com.paylink.contracts.account.VerificationLevel;
import com.paylink.contracts.common.Money;
import com.paylink.contracts.fraud.FraudCheckRequest;
import com.paylink.fraud.domain.PaymentAttempt;
import com.paylink.fraud.domain.PaymentAttemptRepository;
import com.paylink.fraud.domain.FraudAccountVelocityLock;
import com.paylink.fraud.domain.FraudAccountVelocityLockRepository;

class PaymentAttemptServiceTests {
	private static final Instant NOW = Instant.parse("2026-12-13T10:00:00Z");
	private static final UUID ACCOUNT_ID = UUID.randomUUID();
	private static final UUID PAYMENT_ID = UUID.randomUUID();
	private static final String ATTEMPT_ID = "attempt-001";

	@Test
	void activeAccountAttemptIsPersistedBeforeReturningApprovalForFurtherChecks() {
		AccountPort accounts = mock(AccountPort.class);
		PaymentAttemptRepository attempts = mock(PaymentAttemptRepository.class);
		FraudAccountVelocityLockRepository locks = lockRepository();
		when(accounts.findRequired(ACCOUNT_ID)).thenReturn(account(AccountStatus.ACTIVE));
		when(attempts.saveAndFlush(any(PaymentAttempt.class)))
				.thenAnswer(invocation -> invocation.getArgument(0));
		PaymentAttemptService service = new PaymentAttemptService(accounts, attempts, locks,
				Clock.fixed(NOW, ZoneOffset.UTC));

		PaymentAttemptDecision result = service.recordFirstSeen(request());

		assertTrue(result.permitted());
		assertNull(result.rejectionReason());
		ArgumentCaptor<PaymentAttempt> captor = ArgumentCaptor.forClass(PaymentAttempt.class);
		verify(attempts).saveAndFlush(captor.capture());
		PaymentAttempt stored = captor.getValue();
		assertEquals(ATTEMPT_ID, stored.getPaymentAttemptId());
		assertEquals(ACCOUNT_ID, stored.getAccountId());
		assertEquals(PAYMENT_ID, stored.getPaymentId());
		assertEquals(money("352.50"), stored.getTotalAmount());
		assertEquals(AccountStatus.ACTIVE, stored.getAccountStatus());
		assertNull(stored.getRejectionReason());
		assertEquals(NOW, stored.getAttemptedAt());
		InOrder order = inOrder(accounts, attempts);
		order.verify(accounts).findRequired(ACCOUNT_ID);
		order.verify(attempts).saveAndFlush(any(PaymentAttempt.class));
	}

	@Test
	void blockedAccountAttemptIsPersistedAsRejected() {
		assertRejectedAccountAttempt(AccountStatus.BLOCKED, "ACCOUNT_BLOCKED");
	}

	@Test
	void closedAccountAttemptIsPersistedAsRejected() {
		assertRejectedAccountAttempt(AccountStatus.CLOSED, "ACCOUNT_CLOSED");
	}

	private void assertRejectedAccountAttempt(AccountStatus status, String reason) {
		AccountPort accounts = mock(AccountPort.class);
		PaymentAttemptRepository attempts = mock(PaymentAttemptRepository.class);
		FraudAccountVelocityLockRepository locks = lockRepository();
		when(accounts.findRequired(ACCOUNT_ID)).thenReturn(account(status));
		when(attempts.saveAndFlush(any(PaymentAttempt.class)))
				.thenAnswer(invocation -> invocation.getArgument(0));
		PaymentAttemptService service = new PaymentAttemptService(accounts, attempts, locks,
				Clock.fixed(NOW, ZoneOffset.UTC));

		PaymentAttemptDecision result = service.recordFirstSeen(request());

		assertFalse(result.permitted());
		assertEquals(reason, result.rejectionReason());
		ArgumentCaptor<PaymentAttempt> captor = ArgumentCaptor.forClass(PaymentAttempt.class);
		verify(attempts).saveAndFlush(captor.capture());
		assertEquals(status, captor.getValue().getAccountStatus());
		assertEquals(reason, captor.getValue().getRejectionReason());
	}

	private AccountSnapshot account(AccountStatus status) {
		return new AccountSnapshot(ACCOUNT_ID, AccountType.CUSTOMER, status,
				VerificationLevel.BASIC, null);
	}

	private FraudAccountVelocityLockRepository lockRepository() {
		FraudAccountVelocityLockRepository locks = mock(FraudAccountVelocityLockRepository.class);
		when(locks.lockForAccount(ACCOUNT_ID))
				.thenReturn(Optional.of(mock(FraudAccountVelocityLock.class)));
		return locks;
	}

	private FraudCheckRequest request() {
		return new FraudCheckRequest(ACCOUNT_ID, PAYMENT_ID, money("352.50"), ATTEMPT_ID);
	}

	private static Money money(String amount) {
		return Money.of(new BigDecimal(amount));
	}
}
