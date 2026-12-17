package com.paylink.payment.infrastructure;

import java.math.BigDecimal;
import java.time.Instant;
import java.util.UUID;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.Id;
import jakarta.persistence.Table;

import com.paylink.contracts.common.Money;
import com.paylink.contracts.payment.QuoteSnapshot;

/** JPA representation of a quote's immutable financial snapshot and consumption marker. */
@Entity
@Table(name = "quote_snapshot")
public class QuoteSnapshotEntity {
	@Id
	@Column(name = "quote_id", nullable = false, updatable = false)
	private UUID quoteId;

	@Column(name = "account_id", nullable = false, updatable = false)
	private UUID accountId;

	@Column(name = "agent_account_id", updatable = false)
	private UUID agentAccountId;

	@Column(name = "service_id", nullable = false, updatable = false)
	private UUID serviceId;

	@Column(name = "biller_code", nullable = false, length = 100, updatable = false)
	private String billerCode;

	@Column(name = "service_code", nullable = false, length = 100, updatable = false)
	private String serviceCode;

	@Column(name = "customer_input_fingerprint", nullable = false, length = 64, updatable = false)
	private String customerInputFingerprint;

	@Column(name = "bill_amount", nullable = false, precision = 12, scale = 2, updatable = false)
	private BigDecimal billAmount;

	@Column(name = "fee_amount", nullable = false, precision = 12, scale = 2, updatable = false)
	private BigDecimal feeAmount;

	@Column(name = "total_amount", nullable = false, precision = 12, scale = 2, updatable = false)
	private BigDecimal totalAmount;

	@Column(name = "fee_rule_reference", nullable = false, length = 255, updatable = false)
	private String feeRuleReference;

	@Column(name = "provider_inquiry_reference", length = 255, updatable = false)
	private String providerInquiryReference;

	@Column(name = "created_at", nullable = false, updatable = false)
	private Instant createdAt;

	@Column(name = "expires_at", nullable = false, updatable = false)
	private Instant expiresAt;

	@Column(name = "consumed_by_payment_id", unique = true)
	private UUID consumedByPaymentId;

	@Column(name = "consumed_at")
	private Instant consumedAt;

	protected QuoteSnapshotEntity() {
	}

	private QuoteSnapshotEntity(QuoteSnapshot snapshot) {
		quoteId = snapshot.quoteId();
		accountId = snapshot.accountId();
		agentAccountId = snapshot.agentAccountId();
		serviceId = snapshot.serviceId();
		billerCode = snapshot.billerCode();
		serviceCode = snapshot.serviceCode();
		customerInputFingerprint = snapshot.customerInputFingerprint();
		billAmount = snapshot.billAmount().amount();
		feeAmount = snapshot.feeAmount().amount();
		totalAmount = snapshot.totalAmount().amount();
		feeRuleReference = snapshot.feeRuleReference();
		providerInquiryReference = snapshot.providerInquiryReference();
		createdAt = snapshot.createdAt();
		expiresAt = snapshot.expiresAt();
	}

	static QuoteSnapshotEntity from(QuoteSnapshot snapshot) {
		return new QuoteSnapshotEntity(snapshot);
	}

	QuoteSnapshot toSnapshot() {
		return new QuoteSnapshot(quoteId, accountId, agentAccountId, serviceId, billerCode,
				serviceCode, customerInputFingerprint, Money.of(billAmount), Money.of(feeAmount),
				Money.of(totalAmount), feeRuleReference, createdAt, expiresAt, providerInquiryReference);
	}

	boolean isConsumed() {
		return consumedByPaymentId != null;
	}

	void markConsumed(UUID paymentId, Instant at) {
		consumedByPaymentId = paymentId;
		consumedAt = at;
	}
}
