package com.paylink.fees.domain;

import java.math.BigDecimal;
import java.time.Instant;
import java.util.UUID;

import com.paylink.contracts.account.VerificationLevel;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.Id;
import jakarta.persistence.Table;

/** Single-payment and daily amount limits for an account verification level. */
@Entity
@Table(name = "limit_rule")
public class LimitRule {
	@Id
	@GeneratedValue
	@Column(name = "id", nullable = false, updatable = false)
	private UUID id;

	@Enumerated(EnumType.STRING)
	@Column(name = "verification_level", nullable = false, length = 30, updatable = false)
	private VerificationLevel verificationLevel;

	@Column(name = "daily_limit", nullable = false, precision = 12, scale = 2)
	private BigDecimal dailyLimit;

	@Column(name = "minimum_payment", nullable = false, precision = 12, scale = 2)
	private BigDecimal minimumPayment;

	@Column(name = "maximum_payment", nullable = false, precision = 12, scale = 2)
	private BigDecimal maximumPayment;

	@Column(name = "active_from", nullable = false)
	private Instant activeFrom;

	@Column(name = "active_until", nullable = false)
	private Instant activeUntil;

	@Column(name = "active", nullable = false)
	private boolean active;

	protected LimitRule() {
	}

	public LimitRule(VerificationLevel verificationLevel, BigDecimal dailyLimit,
			BigDecimal minimumPayment, BigDecimal maximumPayment, Instant activeFrom,
			Instant activeUntil, boolean active) {
		this.verificationLevel = verificationLevel;
		this.dailyLimit = dailyLimit;
		this.minimumPayment = minimumPayment;
		this.maximumPayment = maximumPayment;
		this.activeFrom = activeFrom;
		this.activeUntil = activeUntil;
		this.active = active;
	}

	public UUID getId() {
		return id;
	}

	public VerificationLevel getVerificationLevel() {
		return verificationLevel;
	}

	public BigDecimal getDailyLimit() {
		return dailyLimit;
	}

	public BigDecimal getMinimumPayment() {
		return minimumPayment;
	}

	public BigDecimal getMaximumPayment() {
		return maximumPayment;
	}

	public Instant getActiveFrom() {
		return activeFrom;
	}

	public Instant getActiveUntil() {
		return activeUntil;
	}

	public boolean isActive() {
		return active;
	}

	public void deactivate() {
		active = false;
	}

	public void closeAt(Instant effectiveUntil) {
		if (effectiveUntil.isBefore(activeFrom) || effectiveUntil.isAfter(activeUntil)) {
			throw new IllegalArgumentException("effectiveUntil must be inside the current limit window");
		}
		if (effectiveUntil.equals(activeFrom)) {
			deactivate();
		} else {
			activeUntil = effectiveUntil;
		}
	}
}
