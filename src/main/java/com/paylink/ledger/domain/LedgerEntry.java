package com.paylink.ledger.domain;

import java.math.BigDecimal;
import java.util.Objects;
import java.time.Instant;
import java.util.UUID;

import com.paylink.contracts.ledger.LedgerBucket;
import com.paylink.contracts.ledger.LedgerEntryType;

/** An immutable, signed EGP movement in one wallet balance bucket. */
public record LedgerEntry(UUID id, UUID walletId, UUID paymentId, UUID holdId,
		LedgerBucket bucket, BigDecimal signedAmount, LedgerEntryType type,
		Instant createdAt, String operationId, UUID reversalOfEntryId) {

	private static final int MAX_PRECISION = 12;
	private static final int MAX_OPERATION_ID_LENGTH = 255;

	public LedgerEntry {
		Objects.requireNonNull(id, "id must not be null");
		Objects.requireNonNull(walletId, "walletId must not be null");
		Objects.requireNonNull(bucket, "bucket must not be null");
		signedAmount = validateAmount(signedAmount);
		Objects.requireNonNull(type, "type must not be null");
		if ((type == LedgerEntryType.REVERSAL) != (reversalOfEntryId != null)) {
			throw new IllegalArgumentException("only reversal entries must reference a source entry");
		}
		Objects.requireNonNull(createdAt, "createdAt must not be null");
		if (operationId == null || operationId.isBlank()) {
			throw new IllegalArgumentException("operationId must not be blank");
		}
		if (operationId.length() > MAX_OPERATION_ID_LENGTH) {
			throw new IllegalArgumentException("operationId must not exceed "
					+ MAX_OPERATION_ID_LENGTH + " characters");
		}
	}

	public LedgerEntry(UUID id, UUID walletId, UUID paymentId, UUID holdId, LedgerBucket bucket,
			BigDecimal signedAmount, LedgerEntryType type, Instant createdAt, String operationId) {
		this(id, walletId, paymentId, holdId, bucket, signedAmount, type, createdAt, operationId, null);
	}

	public String currency() {
		return "EGP";
	}

	private static BigDecimal validateAmount(BigDecimal amount) {
		Objects.requireNonNull(amount, "signedAmount must not be null");
		if (amount.signum() == 0) {
			throw new IllegalArgumentException("signedAmount must not be zero");
		}
		if (amount.stripTrailingZeros().scale() > 2) {
			throw new IllegalArgumentException("EGP amounts support at most two decimal places");
		}
		BigDecimal normalized = amount.setScale(2);
		if (normalized.precision() > MAX_PRECISION) {
			throw new IllegalArgumentException("signedAmount exceeds NUMERIC(12,2)");
		}
		return normalized;
	}
}
