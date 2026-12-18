package com.paylink.ledger.application;

import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.doAnswer;
import static org.mockito.Mockito.doThrow;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;

import java.math.BigDecimal;
import java.time.Clock;
import java.time.Instant;
import java.time.ZoneOffset;
import java.util.List;
import java.util.Optional;
import java.util.UUID;
import java.util.concurrent.atomic.AtomicReference;

import com.paylink.contracts.audit.AuditPort;
import com.paylink.contracts.ledger.LedgerBucket;
import com.paylink.contracts.ledger.LedgerEntryPosting;
import com.paylink.contracts.ledger.LedgerEntryType;
import com.paylink.contracts.ledger.LedgerPostingCommand;
import com.paylink.ledger.domain.LedgerEntry;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

@ExtendWith(MockitoExtension.class)
class LedgerPostingServiceTests {
	private static final Instant NOW = Instant.parse("2026-12-18T12:00:00Z");

	@Mock
	private LedgerPostingStore store;

	@Mock
	private AuditPort auditPort;

	private LedgerPostingService service;

	@BeforeEach
	void setUp() {
		service = new LedgerPostingService(store, auditPort,
				Clock.fixed(NOW, ZoneOffset.UTC));
	}

	@Test
	void rejectsUnbalancedInternalMovementsEvenWhenExternalTopUpIsPresent() {
		UUID wallet = UUID.randomUUID();
		var command = new LedgerPostingCommand(null, null, "unbalanced", "Invalid transfer",
				List.of(new LedgerEntryPosting(wallet, null, LedgerBucket.AVAILABLE,
						new BigDecimal("10.00"), LedgerEntryType.TOP_UP),
						new LedgerEntryPosting(wallet, null, LedgerBucket.AVAILABLE,
								new BigDecimal("-10.00"), LedgerEntryType.AGENT_CASH_TRANSFER)));
		assertThrows(IllegalArgumentException.class, () -> service.post(command));
		verify(store, never()).appendEntries(any());
		verifyNoInteractions(auditPort);
	}

	@Test
	void acceptsBalancedInternalMovement() {
		var command = new LedgerPostingCommand(null, null, "balanced", "Transfer",
				List.of(new LedgerEntryPosting(UUID.randomUUID(), null, LedgerBucket.AVAILABLE,
						new BigDecimal("-10.00"), LedgerEntryType.AGENT_CASH_TRANSFER),
						new LedgerEntryPosting(UUID.randomUUID(), null, LedgerBucket.AVAILABLE,
								new BigDecimal("10.00"), LedgerEntryType.AGENT_CASH_TRANSFER)));
		service.post(command);
		verify(store).appendEntries(any());
	}

	@Test
	void rejectsReversalOfOnlyOneSideOfAnInternalTransfer() {
		UUID sourceId = UUID.randomUUID();
		UUID wallet = UUID.randomUUID();
		var source = new LedgerEntry(sourceId, wallet, null, null, LedgerBucket.AVAILABLE,
				new BigDecimal("-10.00"), LedgerEntryType.AGENT_CASH_TRANSFER, NOW, "transfer");
		when(store.findEntryById(sourceId)).thenReturn(Optional.of(source));
		var reversal = reversalCommand(sourceId, wallet, new BigDecimal("10.00"));
		assertThrows(IllegalArgumentException.class, () -> service.post(reversal));
		verify(store, never()).appendEntries(any());
	}

	@Test
	void appendsAnAtomicPostingAndAuditsItsOperation() {
		LedgerPostingCommand command = command("operation-success", new BigDecimal("-25.00"));

		service.post(command);

		verify(store).lockOperation(command.operationId());
		verify(store).appendOperation(any(), any(), any(), any(), any(), any());
		verify(store).appendEntries(any());
		verify(auditPort).record(any());
	}

	@Test
	void longLedgerOperationGetsABoundedNamespacedAuditId() {
		LedgerPostingCommand command = command("x".repeat(255), new BigDecimal("25.00"));
		service.post(command);
		var audit = org.mockito.ArgumentCaptor.forClass(com.paylink.contracts.audit.AuditRecordCommand.class);
		verify(auditPort).record(audit.capture());
		org.junit.jupiter.api.Assertions.assertTrue(audit.getValue().operationId().startsWith("ledger:"));
		org.junit.jupiter.api.Assertions.assertTrue(audit.getValue().operationId().length() <= 200);
	}

	@Test
	void exactOperationRetryDoesNotAppendOrAuditTwice() {
		LedgerPostingCommand command = command("operation-replay", new BigDecimal("25.00"));
		AtomicReference<String> fingerprint = new AtomicReference<>();
		when(store.findFingerprint(command.operationId())).thenAnswer(invocation ->
				Optional.ofNullable(fingerprint.get()));
		doAnswer(invocation -> {
			fingerprint.set(invocation.getArgument(1));
			return null;
		}).when(store).appendOperation(any(), any(), any(), any(), any(), any());

		service.post(command);
		service.post(command);

		verify(store, org.mockito.Mockito.times(1))
				.appendOperation(any(), any(), any(), any(), any(), any());
		verify(store, org.mockito.Mockito.times(1)).appendEntries(any());
		verify(auditPort, org.mockito.Mockito.times(1)).record(any());
	}

	@Test
	void conflictingReuseOfOperationIdIsRejectedWithoutNewWrites() {
		LedgerPostingCommand command = command("operation-conflict", new BigDecimal("25.00"));
		when(store.findFingerprint(command.operationId())).thenReturn(Optional.of("different"));

		assertThrows(LedgerPostingConflictException.class, () -> service.post(command));

		verify(store, never()).appendOperation(any(), any(), any(), any(), any(), any());
		verify(store, never()).appendEntries(any());
		verifyNoInteractions(auditPort);
	}

	@Test
	void rejectsInvalidAmountBeforeTakingOperationLock() {
		LedgerPostingCommand command = command("operation-zero", BigDecimal.ZERO);

		assertThrows(IllegalArgumentException.class, () -> service.post(command));

		verifyNoInteractions(store, auditPort);
	}

	@Test
	void propagatesAuditFailureSoTheTransactionCanRollBack() {
		LedgerPostingCommand command = command("operation-audit-failure", new BigDecimal("25.00"));
		doThrow(new IllegalStateException("audit unavailable")).when(auditPort).record(any());

		assertThrows(IllegalStateException.class, () -> service.post(command));

		verify(store).appendOperation(any(), any(), any(), any(), any(), any());
		verify(store).appendEntries(any());
	}

	@Test
	void postsExactOppositeMovementLinkedToItsSource() {
		UUID sourceId = UUID.randomUUID();
		UUID walletId = UUID.randomUUID();
		LedgerEntry source = new LedgerEntry(sourceId, walletId, null, null,
				LedgerBucket.AVAILABLE, new BigDecimal("12.00"), LedgerEntryType.TOP_UP,
				NOW, "original-operation");
		LedgerPostingCommand command = new LedgerPostingCommand(null, null, "reversal-operation",
				"Correct top-up", List.of(new LedgerEntryPosting(walletId, null,
						LedgerBucket.AVAILABLE, new BigDecimal("-12.00"),
						LedgerEntryType.REVERSAL, sourceId)));
		when(store.findEntryById(sourceId)).thenReturn(Optional.of(source));

		service.post(command);

		verify(store).appendEntries(any());
		verify(auditPort).record(any());
	}

	@Test
	void rejectsWrongReversalAmountAndAlreadyReversedSource() {
		UUID sourceId = UUID.randomUUID();
		UUID walletId = UUID.randomUUID();
		LedgerEntry source = new LedgerEntry(sourceId, walletId, null, null,
				LedgerBucket.AVAILABLE, new BigDecimal("12.00"), LedgerEntryType.TOP_UP,
				NOW, "original-operation");
		when(store.findEntryById(sourceId)).thenReturn(Optional.of(source));
		LedgerPostingCommand wrongAmount = reversalCommand(sourceId, walletId, new BigDecimal("-11.00"));

		assertThrows(InvalidLedgerReversalException.class, () -> service.post(wrongAmount));

		when(store.hasReversal(sourceId)).thenReturn(true);
		LedgerPostingCommand duplicate = reversalCommand(sourceId, walletId, new BigDecimal("-12.00"));
		assertThrows(InvalidLedgerReversalException.class, () -> service.post(duplicate));
		verify(store, never()).appendEntries(any());
	}

	@Test
	void rejectsAReversalWhenItsSourceCannotBeFound() {
		UUID sourceId = UUID.randomUUID();
		LedgerPostingCommand command = reversalCommand(sourceId, UUID.randomUUID(),
				new BigDecimal("-1.00"));
		when(store.findEntryById(sourceId)).thenReturn(Optional.empty());

		assertThrows(InvalidLedgerReversalException.class, () -> service.post(command));

		verify(store, never()).appendEntries(any());
	}

	private LedgerPostingCommand reversalCommand(UUID sourceId, UUID walletId, BigDecimal amount) {
		return new LedgerPostingCommand(null, null, "reversal-" + UUID.randomUUID(), "Correction",
				List.of(new LedgerEntryPosting(walletId, null, LedgerBucket.AVAILABLE, amount,
						LedgerEntryType.REVERSAL, sourceId)));
	}

	private LedgerPostingCommand command(String operationId, BigDecimal amount) {
		return new LedgerPostingCommand(null, UUID.randomUUID(), operationId, "Test posting",
				List.of(new LedgerEntryPosting(UUID.randomUUID(), null, LedgerBucket.AVAILABLE,
						amount, LedgerEntryType.TOP_UP)));
	}
}
