package com.paylink.fees.application;

import java.time.Clock;
import java.time.Instant;
import java.util.Objects;

import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import com.paylink.fees.domain.FeeRule;
import com.paylink.fees.domain.LimitRule;
import com.paylink.fees.domain.Promotion;
import com.paylink.fees.infrastructure.FeeRuleRepository;
import com.paylink.fees.infrastructure.LimitRuleRepository;
import com.paylink.fees.infrastructure.PromotionRepository;

/** Creates effective-dated configuration versions without changing quote snapshots. */
@Service
public class FeeConfigurationService {
	private final FeeRuleRepository feeRuleRepository;
	private final PromotionRepository promotionRepository;
	private final LimitRuleRepository limitRuleRepository;
	private final Clock clock;

	public FeeConfigurationService(FeeRuleRepository feeRuleRepository,
			PromotionRepository promotionRepository, LimitRuleRepository limitRuleRepository,
			Clock clock) {
		this.feeRuleRepository = Objects.requireNonNull(feeRuleRepository);
		this.promotionRepository = Objects.requireNonNull(promotionRepository);
		this.limitRuleRepository = Objects.requireNonNull(limitRuleRepository);
		this.clock = Objects.requireNonNull(clock);
	}

	@Transactional
	public FeeRule replaceFeeRule(FeeRule replacement) {
		Objects.requireNonNull(replacement, "replacement must not be null");
		requireNewActiveVersion(replacement.isActive(), replacement.getActiveFrom(),
				replacement.getActiveUntil(), "fee rule");
		Objects.requireNonNull(replacement.getServiceId(), "serviceId must not be null");
		Objects.requireNonNull(replacement.getBillerId(), "billerId must not be null");
		if (replacement.getId() != null) {
			throw new IllegalArgumentException("replacement must be a new fee rule version");
		}

		feeRuleRepository
				.findFirstByServiceIdAndActiveTrueAndActiveFromLessThanEqualAndActiveUntilAfter(
						replacement.getServiceId(), replacement.getActiveFrom(),
						replacement.getActiveFrom())
				.ifPresent(current -> {
					current.closeAt(replacement.getActiveFrom());
					feeRuleRepository.saveAndFlush(current);
				});
		return feeRuleRepository.saveAndFlush(replacement);
	}

	@Transactional
	public Promotion replacePromotion(Promotion replacement) {
		Objects.requireNonNull(replacement, "replacement must not be null");
		requireNewActiveVersion(replacement.isActive(), replacement.getStartsAt(),
				replacement.getEndsAt(), "promotion");
		Objects.requireNonNull(replacement.getBillerId(), "billerId must not be null");
		if (replacement.getId() != null) {
			throw new IllegalArgumentException("replacement must be a new promotion version");
		}

		promotionRepository
				.findFirstByBillerIdAndActiveTrueAndStartsAtLessThanEqualAndEndsAtAfter(
						replacement.getBillerId(), replacement.getStartsAt(),
						replacement.getStartsAt())
				.ifPresent(current -> {
					current.closeAt(replacement.getStartsAt());
					promotionRepository.saveAndFlush(current);
				});
		return promotionRepository.saveAndFlush(replacement);
	}

	@Transactional
	public LimitRule replaceLimitRule(LimitRule replacement) {
		Objects.requireNonNull(replacement, "replacement must not be null");
		requireNewActiveVersion(replacement.isActive(), replacement.getActiveFrom(),
				replacement.getActiveUntil(), "limit rule");
		Objects.requireNonNull(replacement.getVerificationLevel(),
				"verificationLevel must not be null");
		if (replacement.getId() != null) {
			throw new IllegalArgumentException("replacement must be a new limit rule version");
		}

		limitRuleRepository
				.findFirstByVerificationLevelAndActiveTrueAndActiveFromLessThanEqualAndActiveUntilAfter(
						replacement.getVerificationLevel(), replacement.getActiveFrom(),
						replacement.getActiveFrom())
				.ifPresent(current -> {
					current.closeAt(replacement.getActiveFrom());
					limitRuleRepository.saveAndFlush(current);
				});
		return limitRuleRepository.saveAndFlush(replacement);
	}

	private void requireNewActiveVersion(boolean active, Instant effectiveFrom,
			Instant effectiveUntil, String description) {
		Objects.requireNonNull(effectiveFrom, "effectiveFrom must not be null");
		Objects.requireNonNull(effectiveUntil, "effectiveUntil must not be null");
		if (!active) {
			throw new IllegalArgumentException("replacement " + description + " must be active");
		}
		if (effectiveFrom.isBefore(clock.instant())) {
			throw new IllegalArgumentException("configuration changes cannot be backdated");
		}
		if (!effectiveFrom.isBefore(effectiveUntil)) {
			throw new IllegalArgumentException("effectiveFrom must be before effectiveUntil");
		}
	}
}
