package com.paylink.audit.application;

import java.util.Objects;
import java.util.Optional;

import com.paylink.audit.domain.AuditRecord;
import com.paylink.contracts.audit.AuditPort;
import com.paylink.contracts.audit.AuditRecordCommand;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
public class AuditRecordWriter implements AuditPort {

	private final AuditRecordStore store;

	public AuditRecordWriter(AuditRecordStore store) {
		this.store = Objects.requireNonNull(store, "store must not be null");
	}

	@Override
	@Transactional
	public void record(AuditRecordCommand command) {
		Objects.requireNonNull(command, "command must not be null");
		AuditRecord record = toDomain(command);
		store.lockOperation(record.operationId());
		Optional<AuditRecord> existing = store.findByOperationId(record.operationId());
		if (existing.isPresent()) {
			if (existing.get().equals(record)) {
				return;
			}
			throw new AuditOperationConflictException(record.operationId());
		}
		store.append(record);
	}

	private AuditRecord toDomain(AuditRecordCommand command) {
		return new AuditRecord(command.actorAccountId(), command.paymentId(), null,
				command.action(), command.reason(),
				command.occurredAt() == null ? null : command.occurredAt().truncatedTo(java.time.temporal.ChronoUnit.MICROS),
				command.operationId(),
				null, null);
	}
}
