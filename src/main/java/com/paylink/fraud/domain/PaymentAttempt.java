package com.paylink.fraud.domain;

import java.math.BigDecimal;
import java.time.Instant;
import java.util.Objects;
import java.util.UUID;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.Id;
import jakarta.persistence.Table;

import com.paylink.contracts.account.AccountStatus;
import com.paylink.contracts.common.Money;
import com.paylink.contracts.fraud.FraudCheckRequest;

/** Durable record of a first-seen payment attempt and its initial account check. */
@Entity
@Table(name = "payment_attempt")
public class PaymentAttempt {
	@Id
	@Column(name = "payment_attempt_id", nullable = false, length = 100, updatable = false)
	private String paymentAttemptId;

	@Column(name = "payment_id", nullable = false, unique = true, updatable = false)
	private UUID paymentId;

	@Column(name = "account_id", nullable = false, updatable = false)
	private UUID accountId;

	@Column(name = "total_amount", nullable = false, precision = 12, scale = 2, updatable = false)
	private BigDecimal totalAmount;

	@Column(name = "attempted_at", nullable = false, updatable = false)
	private Instant attemptedAt;

	@Enumerated(EnumType.STRING)
	@Column(name = "account_status", nullable = false, length = 20, updatable = false)
	private AccountStatus accountStatus;

	@Column(name = "rejection_reason", length = 100, updatable = false)
	private String rejectionReason;

	protected PaymentAttempt() {
	}

	public PaymentAttempt(FraudCheckRequest request, Instant attemptedAt,
			AccountStatus accountStatus, String rejectionReason) {
		Objects.requireNonNull(request, "request must not be null");
		if (request.paymentAttemptId() == null || request.paymentAttemptId().isBlank()) {
			throw new IllegalArgumentException("paymentAttemptId must not be blank");
		}
		if (request.paymentAttemptId().length() > 100) {
			throw new IllegalArgumentException("paymentAttemptId must not exceed 100 characters");
		}
		this.paymentAttemptId = request.paymentAttemptId();
		this.paymentId = Objects.requireNonNull(request.paymentId(), "paymentId must not be null");
		this.accountId = Objects.requireNonNull(request.accountId(), "accountId must not be null");
		Money amount = Objects.requireNonNull(request.totalAmount(), "totalAmount must not be null");
		if (amount.amount().signum() < 0) {
			throw new IllegalArgumentException("totalAmount must not be negative");
		}
		this.totalAmount = amount.amount();
		this.attemptedAt = Objects.requireNonNull(attemptedAt, "attemptedAt must not be null");
		this.accountStatus = Objects.requireNonNull(accountStatus, "accountStatus must not be null");
		this.rejectionReason = rejectionReason;
	}

	public String getPaymentAttemptId() {
		return paymentAttemptId;
	}

	public UUID getPaymentId() {
		return paymentId;
	}

	public UUID getAccountId() {
		return accountId;
	}

	public Money getTotalAmount() {
		return Money.of(totalAmount);
	}

	public Instant getAttemptedAt() {
		return attemptedAt;
	}

	public AccountStatus getAccountStatus() {
		return accountStatus;
	}

	public String getRejectionReason() {
		return rejectionReason;
	}
}
