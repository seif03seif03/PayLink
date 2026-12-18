package com.paylink.ledger.application;

import java.nio.charset.StandardCharsets;
import java.math.BigDecimal;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.time.Clock;
import java.util.ArrayList;
import java.util.HexFormat;
import java.util.HashSet;
import java.util.List;
import java.util.Objects;
import java.util.Set;
import java.util.UUID;

import com.paylink.contracts.audit.AuditPort;
import com.paylink.contracts.audit.AuditRecordCommand;
import com.paylink.contracts.ledger.LedgerEntryType;
import com.paylink.contracts.ledger.LedgerEntryPosting;
import com.paylink.contracts.ledger.LedgerPort;
import com.paylink.contracts.ledger.LedgerPostingCommand;
import com.paylink.ledger.domain.LedgerEntry;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
public class LedgerPostingService implements LedgerPort {
	private final LedgerPostingStore store;
	private final AuditPort auditPort;
	private final Clock clock;

	public LedgerPostingService(LedgerPostingStore store, AuditPort auditPort, Clock clock) {
		this.store = Objects.requireNonNull(store, "store must not be null");
		this.auditPort = Objects.requireNonNull(auditPort, "auditPort must not be null");
		this.clock = Objects.requireNonNull(clock, "clock must not be null");
	}

	@Override
	@Transactional
	public void post(LedgerPostingCommand command) {
		Objects.requireNonNull(command, "command must not be null");
		var occurredAt = clock.instant();
		List<LedgerEntry> entries = entries(command, occurredAt);
		String fingerprint = fingerprint(command, entries);
		store.lockOperation(command.operationId());
		var existing = store.findFingerprint(command.operationId());
		if (existing.isPresent()) {
			if (!existing.get().equals(fingerprint)) {
				throw new LedgerPostingConflictException(command.operationId());
			}
			return;
		}
		validateMovements(entries);

		store.appendOperation(command.operationId(), fingerprint, command.actorAccountId(),
				command.paymentId(), command.reason(), occurredAt);
		store.appendEntries(entries);
		auditPort.record(new AuditRecordCommand(command.actorAccountId(), command.paymentId(),
				"LEDGER_POSTED", command.reason(), occurredAt, auditOperationId(command.operationId())));
	}

	private String auditOperationId(String operationId) {
		try {
			byte[] hash = MessageDigest.getInstance("SHA-256").digest(operationId.getBytes(StandardCharsets.UTF_8));
			return "ledger:" + HexFormat.of().formatHex(hash);
		} catch (NoSuchAlgorithmException exception) {
			throw new IllegalStateException("SHA-256 unavailable", exception);
		}
	}

	private List<LedgerEntry> entries(LedgerPostingCommand command,
			java.time.Instant occurredAt) {
		List<LedgerEntry> entries = new ArrayList<>();
		for (LedgerEntryPosting posting : command.entries()) {
			Objects.requireNonNull(posting, "entry posting must not be null");
			entries.add(new LedgerEntry(UUID.randomUUID(), posting.walletId(), command.paymentId(),
					posting.holdId(), posting.bucket(), posting.signedAmount(), posting.type(),
				occurredAt, command.operationId(), posting.reversalOfEntryId()));
		}
		return List.copyOf(entries);
	}

	private void validateMovements(List<LedgerEntry> entries) {
		Set<UUID> sources = new HashSet<>();
		BigDecimal internalTotal = BigDecimal.ZERO;
		for (LedgerEntry reversal : entries) {
			if (reversal.type() != LedgerEntryType.REVERSAL) {
				if (reversal.type() != LedgerEntryType.TOP_UP
						&& reversal.type() != LedgerEntryType.LEGACY_IMPORT) {
					internalTotal = internalTotal.add(reversal.signedAmount());
				}
				continue;
			}
			UUID sourceId = reversal.reversalOfEntryId();
			if (!sources.add(sourceId)) {
				throw new InvalidLedgerReversalException("A posting cannot reverse the same entry twice");
			}
			LedgerEntry source = store.findEntryById(sourceId)
					.orElseThrow(() -> new InvalidLedgerReversalException("Source entry does not exist"));
			if (source.type() == LedgerEntryType.REVERSAL) {
				throw new InvalidLedgerReversalException("A reversal entry cannot itself be reversed");
			}
			if (!source.walletId().equals(reversal.walletId())
					|| !Objects.equals(source.paymentId(), reversal.paymentId())
					|| !Objects.equals(source.holdId(), reversal.holdId())
					|| source.bucket() != reversal.bucket()
					|| source.signedAmount().negate().compareTo(reversal.signedAmount()) != 0) {
				throw new InvalidLedgerReversalException(
						"Reversal must be the exact opposite movement in the source wallet and bucket");
			}
			if (store.hasReversal(sourceId)) {
				throw new InvalidLedgerReversalException("Source entry has already been reversed");
			}
			if (source.type() != LedgerEntryType.TOP_UP && source.type() != LedgerEntryType.LEGACY_IMPORT) {
				internalTotal = internalTotal.add(reversal.signedAmount());
			}
		}
		if (internalTotal.signum() != 0) {
			throw new IllegalArgumentException("Internal ledger movements must balance to zero");
		}
	}

	private String fingerprint(LedgerPostingCommand command, List<LedgerEntry> entries) {
		try {
			MessageDigest digest = MessageDigest.getInstance("SHA-256");
			add(digest, command.actorAccountId());
			add(digest, command.paymentId());
			add(digest, command.reason());
			for (LedgerEntry entry : entries) {
				add(digest, entry.walletId());
				add(digest, entry.paymentId());
				add(digest, entry.holdId());
				add(digest, entry.bucket());
				add(digest, entry.signedAmount().toPlainString());
				add(digest, entry.type());
				add(digest, entry.reversalOfEntryId());
			}
			return HexFormat.of().formatHex(digest.digest());
		} catch (NoSuchAlgorithmException exception) {
			throw new IllegalStateException("SHA-256 unavailable", exception);
		}
	}

	private void add(MessageDigest digest, Object value) {
		byte[] bytes = String.valueOf(value).getBytes(StandardCharsets.UTF_8);
		byte[] length = Integer.toString(bytes.length).getBytes(StandardCharsets.UTF_8);
		digest.update(length);
		digest.update((byte) ':');
		digest.update(bytes);
	}
}
