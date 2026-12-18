package com.paylink.account.application;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import java.time.Clock;
import java.time.Instant;
import java.time.ZoneOffset;
import java.util.Optional;
import java.util.UUID;

import com.paylink.account.domain.AccountType;
import com.paylink.account.domain.UserAccount;
import com.paylink.contracts.account.AccountSnapshot;
import com.paylink.contracts.account.AccountStatus;
import com.paylink.contracts.account.VerificationLevel;
import com.paylink.contracts.audit.AuditPort;
import com.paylink.contracts.audit.AuditRecordCommand;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;

class AccountStatusServiceTests {
	private static final Instant NOW = Instant.parse("2026-12-18T12:00:00Z");
	private final UUID accountId = UUID.randomUUID();
	private final UUID supportId = UUID.randomUUID();
	private UserAccountStore accounts;
	private AuditPort audit;
	private AccountStatusService service;

	@BeforeEach
	void setUp() {
		accounts = org.mockito.Mockito.mock(UserAccountStore.class);
		audit = org.mockito.Mockito.mock(AuditPort.class);
		service = new AccountStatusService(accounts, audit, Clock.fixed(NOW, ZoneOffset.UTC));
	}

	@Test
	void returnsAuthoritativeAccountSnapshot() {
		when(accounts.findById(accountId)).thenReturn(Optional.of(account()));

		assertEquals(new AccountSnapshot(accountId, com.paylink.contracts.account.AccountType.CUSTOMER,
				AccountStatus.ACTIVE,
				VerificationLevel.BASIC, null), service.findRequired(accountId));
	}

	@Test
	void anExpiredTemporaryBlockIsReportedAsActive() {
		UserAccount blocked = account().blockUntil(NOW.minusSeconds(1));
		when(accounts.findById(accountId)).thenReturn(Optional.of(blocked));

		assertEquals(AccountStatus.ACTIVE, service.findRequired(accountId).status());
	}

	@Test
	void systemBlockUpdatesAccountAndAuditsWithNoActor() {
		Instant until = NOW.plusSeconds(600);
		when(accounts.findForUpdate(accountId)).thenReturn(Optional.of(account()));
		when(accounts.save(any())).thenAnswer(invocation -> invocation.getArgument(0));

		service.blockUntil(accountId, until, "VELOCITY_LIMIT_EXCEEDED", "attempt-123");

		ArgumentCaptor<UserAccount> saved = ArgumentCaptor.forClass(UserAccount.class);
		verify(accounts).save(saved.capture());
		assertEquals(AccountStatus.BLOCKED, saved.getValue().status());
		assertEquals(until, saved.getValue().blockedUntil());
		ArgumentCaptor<AuditRecordCommand> command = ArgumentCaptor.forClass(AuditRecordCommand.class);
		verify(audit).record(command.capture());
		assertNull(command.getValue().actorAccountId());
		assertEquals("ACCOUNT_BLOCKED", command.getValue().action());
		assertEquals("attempt-123", command.getValue().operationId());
	}

	@Test
	void supportBlockAndUnblockAuditSupportActorAndReason() {
		when(accounts.findForUpdate(accountId)).thenReturn(Optional.of(account()));
		when(accounts.save(any())).thenAnswer(invocation -> invocation.getArgument(0));
		service.blockBySupport(accountId, null, "Suspected fraud", "support-block-1", supportId);

		UserAccount blocked = account().blockUntil(null);
		when(accounts.findForUpdate(accountId)).thenReturn(Optional.of(blocked));
		service.unblockBySupport(accountId, "Investigation complete", "support-unblock-1", supportId);

		ArgumentCaptor<UserAccount> saved = ArgumentCaptor.forClass(UserAccount.class);
		org.mockito.Mockito.verify(accounts, org.mockito.Mockito.times(2)).save(saved.capture());
		assertEquals(AccountStatus.ACTIVE, saved.getAllValues().get(1).status());
		ArgumentCaptor<AuditRecordCommand> commands = ArgumentCaptor.forClass(AuditRecordCommand.class);
		org.mockito.Mockito.verify(audit, org.mockito.Mockito.times(2)).record(commands.capture());
		assertEquals(supportId, commands.getAllValues().get(0).actorAccountId());
		assertEquals("Suspected fraud", commands.getAllValues().get(0).reason());
		assertEquals("ACCOUNT_UNBLOCKED", commands.getAllValues().get(1).action());
	}

	@Test
	void repeatingCurrentStateDoesNotWriteOrAuditAgain() {
		when(accounts.findForUpdate(accountId)).thenReturn(Optional.of(account().blockUntil(null)),
				Optional.of(account()));

		service.blockBySupport(accountId, NOW.plusSeconds(600), "Duplicate", "block-2", supportId);
		service.unblockBySupport(accountId, "Already active", "unblock-2", supportId);

		verify(accounts, never()).save(any());
		org.mockito.Mockito.verifyNoInteractions(audit);
	}

	@Test
	void rejectsBlankReasonAndAuditFailurePropagates() {
		assertThrows(IllegalArgumentException.class,
				() -> service.blockBySupport(accountId, null, " ", "block-3", supportId));
		when(accounts.findForUpdate(accountId)).thenReturn(Optional.of(account()));
		when(accounts.save(any())).thenAnswer(invocation -> invocation.getArgument(0));
		org.mockito.Mockito.doThrow(new IllegalStateException("audit unavailable"))
				.when(audit).record(any());

		assertThrows(IllegalStateException.class,
				() -> service.blockBySupport(accountId, null, "Reason", "block-4", supportId));
	}

	private UserAccount account() {
		return UserAccount.register(accountId, "+201001234567", "Nada", "hashed-password",
				AccountType.CUSTOMER, NOW);
	}
}
