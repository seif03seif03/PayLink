package com.paylink.fees.application;

import java.math.BigDecimal;
import java.time.Clock;
import java.time.Instant;
import java.util.Objects;
import java.util.UUID;

import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Isolation;
import org.springframework.transaction.annotation.Propagation;
import org.springframework.transaction.annotation.Transactional;

import com.paylink.contracts.common.Money;
import com.paylink.contracts.fee.FeeCalculator;
import com.paylink.contracts.fee.FeeQuote;
import com.paylink.fees.domain.FeeRule;
import com.paylink.fees.domain.FeeRuleNotFoundException;
import com.paylink.fees.domain.Promotion;
import com.paylink.fees.infrastructure.FeeRuleRepository;
import com.paylink.fees.infrastructure.PromotionRepository;

/** Calculates exact EGP quotes from the effective stored rule and promotion. */
@Service
public class FeeCalculationService implements FeeCalculator {
	private static final BigDecimal AGENT_COMMISSION_RATE = new BigDecimal("0.40");
	private static final BigDecimal ZERO = BigDecimal.ZERO;

	private final FeeRuleRepository feeRuleRepository;
	private final PromotionRepository promotionRepository;
	private final Clock clock;

	public FeeCalculationService(FeeRuleRepository feeRuleRepository,
			PromotionRepository promotionRepository, Clock clock) {
		this.feeRuleRepository = Objects.requireNonNull(feeRuleRepository);
		this.promotionRepository = Objects.requireNonNull(promotionRepository);
		this.clock = Objects.requireNonNull(clock);
	}

	@Override
	@Transactional(readOnly = true, isolation = Isolation.REPEATABLE_READ,
			propagation = Propagation.REQUIRES_NEW)
	public FeeQuote quote(UUID serviceId, Money billAmount) {
		Objects.requireNonNull(serviceId, "serviceId must not be null");
		Objects.requireNonNull(billAmount, "billAmount must not be null");
		if (billAmount.amount().signum() < 0) {
			throw new IllegalArgumentException("billAmount must not be negative");
		}

		Instant now = clock.instant();
		FeeRule rule = feeRuleRepository
				.findFirstByServiceIdAndActiveTrueAndActiveFromLessThanEqualAndActiveUntilAfter(
						serviceId, now, now)
				.orElseThrow(() -> new FeeRuleNotFoundException(serviceId));

		Promotion promotion = promotionRepository
				.findFirstByBillerIdAndActiveTrueAndStartsAtLessThanEqualAndEndsAtAfter(
						rule.getBillerId(), now, now)
				.orElse(null);

		Money fee = promotion == null ? calculateFee(rule, billAmount) : Money.of(ZERO);
		Money total = Money.of(billAmount.amount().add(fee.amount()));
		String ruleReference = Objects.requireNonNull(rule.getId(), "persisted fee rule id").toString();
		return new FeeQuote(fee, total, ruleReference, promotion != null);
	}

	@Override
	public Money agentCommission(Money actualFee) {
		Objects.requireNonNull(actualFee, "actualFee must not be null");
		if (actualFee.amount().signum() < 0) {
			throw new IllegalArgumentException("actualFee must not be negative");
		}
		return Money.rounded(actualFee.amount().multiply(AGENT_COMMISSION_RATE));
	}

	private Money calculateFee(FeeRule rule, Money billAmount) {
		return switch (rule.getRuleType()) {
			case FIXED -> Money.of(Objects.requireNonNull(rule.getFixedAmount(),
					"fixedAmount must be configured"));
			case PERCENTAGE -> percentageFee(rule, billAmount);
			case TIERED -> tieredFee(rule, billAmount);
		};
	}

	private Money percentageFee(FeeRule rule, Money billAmount) {
		BigDecimal percentageRate = Objects.requireNonNull(rule.getPercentageRate(),
				"percentageRate must be configured");
		BigDecimal minimumFee = Objects.requireNonNull(rule.getMinimumFee(),
				"minimumFee must be configured");
		BigDecimal calculated = billAmount.amount().multiply(percentageRate).max(minimumFee);
		return Money.rounded(calculated);
	}

	private Money tieredFee(FeeRule rule, Money billAmount) {
		BigDecimal threshold = Objects.requireNonNull(rule.getThresholdAmount(),
				"thresholdAmount must be configured");
		BigDecimal tierFee = billAmount.amount().compareTo(threshold) <= 0
				? rule.getLowerTierFee() : rule.getUpperTierFee();
		return Money.of(Objects.requireNonNull(tierFee, "tier fee must be configured"));
	}
}
