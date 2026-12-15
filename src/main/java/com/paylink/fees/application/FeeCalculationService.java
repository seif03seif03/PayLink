package com.paylink.fees.application;

import java.math.BigDecimal;
import java.time.Clock;
import java.time.Instant;
import java.util.List;
import java.util.Objects;
import java.util.UUID;

import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Isolation;
import org.springframework.transaction.annotation.Propagation;
import org.springframework.transaction.annotation.Transactional;

import com.paylink.contracts.common.Money;
import com.paylink.contracts.fee.FeeCalculator;
import com.paylink.contracts.fee.FeeQuote;
import com.paylink.fees.application.strategy.FeeCalculationStrategy;
import com.paylink.fees.domain.FeeRule;
import com.paylink.fees.domain.FeeRuleNotFoundException;
import com.paylink.fees.domain.Promotion;
import com.paylink.fees.infrastructure.FeeRuleRepository;
import com.paylink.fees.infrastructure.PromotionRepository;

/** Calculates exact EGP quotes from the effective stored rule and promotion. */
@Service
public class FeeCalculationService implements FeeCalculator {
	private static final BigDecimal AGENT_COMMISSION_RATE = new BigDecimal("0.40");

	private final FeeRuleRepository feeRuleRepository;
	private final PromotionRepository promotionRepository;
	private final Clock clock;
	private final List<FeeCalculationStrategy> strategies;

	public FeeCalculationService(FeeRuleRepository feeRuleRepository,
			PromotionRepository promotionRepository, Clock clock,
			List<FeeCalculationStrategy> strategies) {
		this.feeRuleRepository = Objects.requireNonNull(feeRuleRepository);
		this.promotionRepository = Objects.requireNonNull(promotionRepository);
		this.clock = Objects.requireNonNull(clock);
		this.strategies = List.copyOf(Objects.requireNonNull(strategies,
				"strategies must not be null"));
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

		boolean promotionApplied = promotion != null;
		Money fee = selectStrategy(rule, promotionApplied).calculate(rule, billAmount);
		Money total = Money.of(billAmount.amount().add(fee.amount()));
		String ruleReference = Objects.requireNonNull(rule.getId(), "persisted fee rule id").toString();
		return new FeeQuote(fee, total, ruleReference, promotionApplied);
	}

	@Override
	public Money agentCommission(Money actualFee) {
		Objects.requireNonNull(actualFee, "actualFee must not be null");
		if (actualFee.amount().signum() < 0) {
			throw new IllegalArgumentException("actualFee must not be negative");
		}
		return Money.rounded(actualFee.amount().multiply(AGENT_COMMISSION_RATE));
	}

	private FeeCalculationStrategy selectStrategy(FeeRule rule, boolean promotionApplied) {
		List<FeeCalculationStrategy> matches = strategies.stream()
				.filter(strategy -> strategy.supports(rule, promotionApplied))
				.toList();
		if (matches.size() != 1) {
			throw new IllegalStateException("Expected exactly one fee calculation strategy, found "
					+ matches.size());
		}
		return matches.get(0);
	}
}
