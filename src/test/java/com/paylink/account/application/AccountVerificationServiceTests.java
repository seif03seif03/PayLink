package com.paylink.account.application;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.inOrder;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import java.time.Clock;
import java.time.Instant;
import java.time.ZoneOffset;
import java.util.Optional;
import java.util.UUID;

import com.paylink.account.domain.AccountType;
import com.paylink.account.domain.UserAccount;
import com.paylink.account.domain.VerificationRequest;
import com.paylink.account.domain.VerificationRequestStatus;
import com.paylink.contracts.account.VerificationLevel;
import com.paylink.contracts.audit.AuditPort;
import com.paylink.contracts.audit.AuditRecordCommand;
import com.paylink.contracts.notification.NotificationRequestedEvent;
import org.springframework.context.ApplicationEventPublisher;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;
import org.mockito.InOrder;

class AccountVerificationServiceTests {
	private static final Instant NOW = Instant.parse("2026-12-18T12:00:00Z");
	private final UUID accountId = UUID.randomUUID();
	private final UUID adminId = UUID.randomUUID();
	private AccountVerificationStore requests;
	private UserAccountStore accounts;
	private AuditPort audit;
	private ApplicationEventPublisher events;
	private AccountVerificationService service;

	@BeforeEach
	void setUp() {
		requests = org.mockito.Mockito.mock(AccountVerificationStore.class);
		accounts = org.mockito.Mockito.mock(UserAccountStore.class);
		audit = org.mockito.Mockito.mock(AuditPort.class);
		events = org.mockito.Mockito.mock(ApplicationEventPublisher.class);
		service = new AccountVerificationService(accounts, requests, audit,
				Clock.fixed(NOW, ZoneOffset.UTC), events);
	}

	@Test
	void customerCanSubmitSimulatedIdForReview() {
		when(accounts.findForUpdate(accountId)).thenReturn(Optional.of(account()));
		when(requests.findPendingByAccountId(accountId)).thenReturn(Optional.empty());
		when(requests.save(any())).thenAnswer(invocation -> invocation.getArgument(0));

		VerificationRequest request = service.requestVerification(accountId, "SIM-ID-12345");

		assertEquals(VerificationRequestStatus.PENDING, request.status());
		assertEquals(accountId, request.accountId());
		assertEquals("SIM-ID-12345", request.simulatedId());
		assertEquals(NOW, request.submittedAt());
		org.mockito.Mockito.verifyNoInteractions(audit);
	}

	@Test
	void adminApprovalUpgradesAccountAndAuditsApprover() {
		VerificationRequest request = VerificationRequest.submit(UUID.randomUUID(), accountId,
				"SIM-ID-12345", NOW);
		when(requests.findById(request.id())).thenReturn(Optional.of(request));
		when(requests.save(any())).thenAnswer(invocation -> invocation.getArgument(0));
		when(accounts.findForUpdate(accountId)).thenReturn(Optional.of(account()));
		when(accounts.save(any())).thenAnswer(invocation -> invocation.getArgument(0));

		service.decideVerification(request.id(), adminId, true, "Identity verified");

		ArgumentCaptor<UserAccount> savedAccount = ArgumentCaptor.forClass(UserAccount.class);
		verify(accounts).save(savedAccount.capture());
		assertEquals(VerificationLevel.VERIFIED, savedAccount.getValue().verificationLevel());
		ArgumentCaptor<VerificationRequest> savedRequest = ArgumentCaptor.forClass(VerificationRequest.class);
		InOrder order = inOrder(accounts, requests, audit);
		order.verify(accounts).save(any());
		order.verify(requests).save(savedRequest.capture());
		ArgumentCaptor<AuditRecordCommand> command = ArgumentCaptor.forClass(AuditRecordCommand.class);
		order.verify(audit).record(command.capture());
		assertEquals(VerificationRequestStatus.APPROVED, savedRequest.getValue().status());
		assertEquals(adminId, savedRequest.getValue().decidedBy());
		assertEquals(adminId, command.getValue().actorAccountId());
		assertEquals("ACCOUNT_VERIFICATION_APPROVED", command.getValue().action());
	}

	@Test
	void rejectionLeavesAccountBasicAndAuditsReason() {
		VerificationRequest request = VerificationRequest.submit(UUID.randomUUID(), accountId,
				"SIM-ID-12345", NOW);
		when(requests.findById(request.id())).thenReturn(Optional.of(request));
		when(requests.save(any())).thenAnswer(invocation -> invocation.getArgument(0));

		service.decideVerification(request.id(), adminId, false, "Image is not readable");

		org.mockito.Mockito.verify(accounts, org.mockito.Mockito.never()).save(any());
		ArgumentCaptor<VerificationRequest> savedRequest = ArgumentCaptor.forClass(VerificationRequest.class);
		verify(requests).save(savedRequest.capture());
		assertEquals(VerificationRequestStatus.REJECTED, savedRequest.getValue().status());
		ArgumentCaptor<AuditRecordCommand> command = ArgumentCaptor.forClass(AuditRecordCommand.class);
		verify(audit).record(command.capture());
		assertEquals("Image is not readable", command.getValue().reason());
		assertEquals("ACCOUNT_VERIFICATION_REJECTED", command.getValue().action());
		ArgumentCaptor<NotificationRequestedEvent> notification =
				ArgumentCaptor.forClass(NotificationRequestedEvent.class);
		verify(events).publishEvent(notification.capture());
		assertEquals(accountId, notification.getValue().recipientAccountId());
		assertTrue(notification.getValue().message().contains("Image is not readable"));
	}

	@Test
	void repeatedPendingRequestAndRepeatedDecisionAreRejected() {
		when(accounts.findForUpdate(accountId)).thenReturn(Optional.of(account()));
		when(requests.findPendingByAccountId(accountId)).thenReturn(Optional.of(VerificationRequest.submit(
				UUID.randomUUID(), accountId, "SIM-ID-12345", NOW)));
		assertThrows(ExistingVerificationRequestException.class,
				() -> service.requestVerification(accountId, "SIM-ID-67890"));

		VerificationRequest decided = VerificationRequest.submit(UUID.randomUUID(), accountId,
				"SIM-ID-12345", NOW).decide(VerificationRequestStatus.REJECTED,
				adminId, "Unreadable", NOW);
		when(requests.findById(decided.id())).thenReturn(Optional.of(decided));
		assertThrows(InvalidVerificationRequestException.class,
				() -> service.decideVerification(decided.id(), adminId, true, "Retry"));
	}

	@Test
	void profileUpdateChangesOnlyDisplayName() {
		when(accounts.findForUpdate(accountId)).thenReturn(Optional.of(account()));
		when(accounts.save(any())).thenAnswer(invocation -> invocation.getArgument(0));

		UserAccount updated = service.updateDisplayName(accountId, "Nada M.");

		assertEquals("Nada M.", updated.displayName());
		assertEquals("+201001234567", updated.phone());
		verify(accounts).save(updated);
	}

	private UserAccount account() {
		return UserAccount.register(accountId, "+201001234567", "Nada", "hashed-password",
				AccountType.CUSTOMER, NOW);
	}
}
