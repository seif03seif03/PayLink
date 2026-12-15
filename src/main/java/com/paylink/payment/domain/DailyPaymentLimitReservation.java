package com.paylink.payment.domain;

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

import com.paylink.contracts.common.Money;

/** Idempotent reservation of one quote's bill amount against its Cairo business day. */
@Entity
@Table(name = "daily_payment_limit_reservation")
public class DailyPaymentLimitReservation {
	@Id
	@Column(name = "operation_id", nullable = false, length = 100, updatable = false)
	private String operationId;

	@Column(name = "account_id", nullable = false, updatable = false)
	private UUID accountId;

	@Column(name = "bill_amount", nullable = false, precision = 12, scale = 2, updatable = false)
	private BigDecimal billAmount;

	@Column(name = "business_day_start", nullable = false, updatable = false)
	private Instant businessDayStart;

	@Column(name = "business_day_end", nullable = false, updatable = false)
	private Instant businessDayEnd;

	@Enumerated(EnumType.STRING)
	@Column(name = "status", nullable = false, length = 20)
	private PaymentLimitReservationStatus status;

	protected DailyPaymentLimitReservation() {
	}

	public DailyPaymentLimitReservation(String operationId, UUID accountId, Money billAmount,
			Instant businessDayStart, Instant businessDayEnd) {
		if (operationId == null || operationId.isBlank() || operationId.length() > 100) {
			throw new IllegalArgumentException("operationId must contain 1 to 100 characters");
		}
		this.operationId = operationId;
		this.accountId = Objects.requireNonNull(accountId, "accountId must not be null");
		Money amount = Objects.requireNonNull(billAmount, "billAmount must not be null");
		if (amount.amount().signum() <= 0) {
			throw new IllegalArgumentException("billAmount must be greater than zero");
		}
		this.billAmount = amount.amount();
		this.businessDayStart = Objects.requireNonNull(businessDayStart,
				"businessDayStart must not be null");
		this.businessDayEnd = Objects.requireNonNull(businessDayEnd,
				"businessDayEnd must not be null");
		if (!businessDayStart.isBefore(businessDayEnd)) {
			throw new IllegalArgumentException("business day must have a positive duration");
		}
		this.status = PaymentLimitReservationStatus.RESERVED;
	}

	public String getOperationId() {
		return operationId;
	}

	public UUID getAccountId() {
		return accountId;
	}

	public Money getBillAmount() {
		return Money.of(billAmount);
	}

	public Instant getBusinessDayStart() {
		return businessDayStart;
	}

	public Instant getBusinessDayEnd() {
		return businessDayEnd;
	}

	public PaymentLimitReservationStatus getStatus() {
		return status;
	}

	public void commit() {
		if (status == PaymentLimitReservationStatus.RELEASED) {
			throw new IllegalStateException("released reservation cannot be committed");
		}
		status = PaymentLimitReservationStatus.COMMITTED;
	}

	public void release() {
		if (status == PaymentLimitReservationStatus.COMMITTED) {
			throw new IllegalStateException("committed reservation cannot be released");
		}
		status = PaymentLimitReservationStatus.RELEASED;
	}
}
