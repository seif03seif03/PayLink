package com.paylink.contracts.payment;

import java.time.Instant;
import java.util.Objects;
import java.util.UUID;

import com.paylink.contracts.common.Money;

/** Immutable server-side input to payment initiation. */
public record QuoteSnapshot(UUID quoteId, UUID accountId, UUID agentAccountId, UUID serviceId,
		String billerCode, String serviceCode, String customerInputFingerprint, Money billAmount,
		Money feeAmount, Money totalAmount, String feeRuleReference, Instant createdAt,
		Instant expiresAt, String providerInquiryReference) {
	public QuoteSnapshot {
		Objects.requireNonNull(quoteId, "quoteId must not be null");
		Objects.requireNonNull(accountId, "accountId must not be null");
		Objects.requireNonNull(serviceId, "serviceId must not be null");
		requireText(billerCode, "billerCode");
		requireText(serviceCode, "serviceCode");
		requireText(customerInputFingerprint, "customerInputFingerprint");
		Objects.requireNonNull(billAmount, "billAmount must not be null");
		Objects.requireNonNull(feeAmount, "feeAmount must not be null");
		Objects.requireNonNull(totalAmount, "totalAmount must not be null");
		requireText(feeRuleReference, "feeRuleReference");
		Objects.requireNonNull(createdAt, "createdAt must not be null");
		Objects.requireNonNull(expiresAt, "expiresAt must not be null");
		if (billAmount.amount().signum() == 0) {
			throw new IllegalArgumentException("billAmount must be positive");
		}
		if (!totalAmount.amount().equals(billAmount.amount().add(feeAmount.amount()))) {
			throw new IllegalArgumentException("totalAmount must equal billAmount plus feeAmount");
		}
		if (!expiresAt.isAfter(createdAt)) {
			throw new IllegalArgumentException("expiresAt must be after createdAt");
		}
	}

	/** Compatibility constructor for snapshots created before provider references were retained. */
	public QuoteSnapshot(UUID quoteId, UUID accountId, UUID agentAccountId, UUID serviceId,
			String billerCode, String serviceCode, String customerInputFingerprint, Money billAmount,
			Money feeAmount, Money totalAmount, String feeRuleReference, Instant createdAt, Instant expiresAt) {
		this(quoteId, accountId, agentAccountId, serviceId, billerCode, serviceCode, customerInputFingerprint,
				billAmount, feeAmount, totalAmount, feeRuleReference, createdAt, expiresAt, null);
	}

	private static void requireText(String value, String name) {
		if (value == null || value.isBlank()) {
			throw new IllegalArgumentException(name + " must not be blank");
		}
	}
}
