package com.paylink.fees.domain;

import java.math.BigDecimal;
import java.time.Instant;
import java.util.UUID;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.Id;
import jakarta.persistence.Table;

/** Effective-dated fee configuration for a catalog service. */
@Entity
@Table(name = "fee_rule")
public class FeeRule {
	@Id
	@GeneratedValue
	@Column(name = "id", nullable = false, updatable = false)
	private UUID id;

	@Column(name = "service_id", nullable = false, updatable = false)
	private UUID serviceId;

	@Column(name = "biller_id", nullable = false, updatable = false)
	private UUID billerId;

	@Enumerated(EnumType.STRING)
	@Column(name = "rule_type", nullable = false, length = 20)
	private FeeRuleType ruleType;

	@Column(name = "fixed_amount", precision = 12, scale = 2)
	private BigDecimal fixedAmount;

	@Column(name = "percentage_rate", precision = 7, scale = 4)
	private BigDecimal percentageRate;

	@Column(name = "minimum_fee", precision = 12, scale = 2)
	private BigDecimal minimumFee;

	@Column(name = "threshold_amount", precision = 12, scale = 2)
	private BigDecimal thresholdAmount;

	@Column(name = "lower_tier_fee", precision = 12, scale = 2)
	private BigDecimal lowerTierFee;

	@Column(name = "upper_tier_fee", precision = 12, scale = 2)
	private BigDecimal upperTierFee;

	@Column(name = "active_from", nullable = false)
	private Instant activeFrom;

	@Column(name = "active_until", nullable = false)
	private Instant activeUntil;

	@Column(name = "active", nullable = false)
	private boolean active;

	protected FeeRule() {
	}

	public FeeRule(UUID serviceId, UUID billerId, FeeRuleType ruleType, BigDecimal fixedAmount,
			BigDecimal percentageRate, BigDecimal minimumFee, BigDecimal thresholdAmount,
			BigDecimal lowerTierFee, BigDecimal upperTierFee, Instant activeFrom,
			Instant activeUntil, boolean active) {
		this.serviceId = serviceId;
		this.billerId = billerId;
		this.ruleType = ruleType;
		this.fixedAmount = fixedAmount;
		this.percentageRate = percentageRate;
		this.minimumFee = minimumFee;
		this.thresholdAmount = thresholdAmount;
		this.lowerTierFee = lowerTierFee;
		this.upperTierFee = upperTierFee;
		this.activeFrom = activeFrom;
		this.activeUntil = activeUntil;
		this.active = active;
	}

	public UUID getId() {
		return id;
	}

	public UUID getServiceId() {
		return serviceId;
	}

	public UUID getBillerId() {
		return billerId;
	}

	public FeeRuleType getRuleType() {
		return ruleType;
	}

	public BigDecimal getFixedAmount() {
		return fixedAmount;
	}

	public BigDecimal getPercentageRate() {
		return percentageRate;
	}

	public BigDecimal getMinimumFee() {
		return minimumFee;
	}

	public BigDecimal getThresholdAmount() {
		return thresholdAmount;
	}

	public BigDecimal getLowerTierFee() {
		return lowerTierFee;
	}

	public BigDecimal getUpperTierFee() {
		return upperTierFee;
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
			throw new IllegalArgumentException("effectiveUntil must be inside the current rule window");
		}
		if (effectiveUntil.equals(activeFrom)) {
			deactivate();
		} else {
			activeUntil = effectiveUntil;
		}
	}
}
