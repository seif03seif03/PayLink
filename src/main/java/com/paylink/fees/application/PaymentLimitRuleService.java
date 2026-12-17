package com.paylink.fees.application;

import java.time.Instant;
import java.util.Objects;

import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import com.paylink.contracts.account.VerificationLevel;
import com.paylink.contracts.common.Money;
import com.paylink.contracts.fee.PaymentLimitRule;
import com.paylink.contracts.fee.PaymentLimitRulePort;
import com.paylink.fees.domain.LimitRule;
import com.paylink.fees.infrastructure.LimitRuleRepository;

/** Returns the effective configured limits for a customer's verification level. */
@Service
public class PaymentLimitRuleService implements PaymentLimitRulePort {
	private final LimitRuleRepository limitRuleRepository;

	public PaymentLimitRuleService(LimitRuleRepository limitRuleRepository) {
		this.limitRuleRepository = Objects.requireNonNull(limitRuleRepository,
				"limitRuleRepository must not be null");
	}

	@Override
	@Transactional(readOnly = true)
	public PaymentLimitRule findRequired(VerificationLevel verificationLevel, Instant at) {
		Objects.requireNonNull(verificationLevel, "verificationLevel must not be null");
		Objects.requireNonNull(at, "at must not be null");
		LimitRule rule = limitRuleRepository
				.findFirstByVerificationLevelAndActiveTrueAndActiveFromLessThanEqualAndActiveUntilAfter(
						verificationLevel, at, at)
				.orElseThrow(() -> new IllegalStateException(
							"No active payment limits for verification level " + verificationLevel));
		return new PaymentLimitRule(Money.of(rule.getDailyLimit()),
				Money.of(rule.getMinimumPayment()), Money.of(rule.getMaximumPayment()));
	}
}
