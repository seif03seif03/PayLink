package com.paylink.fees.application;

import java.time.Clock;
import java.util.Objects;
import java.util.UUID;

import com.paylink.contracts.audit.AuditPort;
import com.paylink.contracts.audit.AuditRecordCommand;
import com.paylink.fees.domain.FeeRule;
import com.paylink.fees.domain.LimitRule;
import com.paylink.fees.domain.Promotion;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/** Applies configuration changes and their audit records in the same transaction. */
@Service
public class AuditedFeeAdministrationService {
	private final FeeConfigurationService configurations;
	private final AuditPort audit;
	private final Clock clock;

	public AuditedFeeAdministrationService(FeeConfigurationService configurations, AuditPort audit, Clock clock) {
		this.configurations = configurations;
		this.audit = audit;
		this.clock = clock;
	}

	@Transactional
	public void replaceFee(UUID actor, FeeRule rule) {
		Objects.requireNonNull(actor, "actor must not be null");
		FeeRule saved = configurations.replaceFeeRule(rule);
		record(actor, "FEE_RULE_CHANGED", "Fee rule " + saved.getId() + " for service "
				+ saved.getServiceId() + " and biller " + saved.getBillerId());
	}

	@Transactional
	public void replaceLimit(UUID actor, LimitRule rule) {
		Objects.requireNonNull(actor, "actor must not be null");
		LimitRule saved = configurations.replaceLimitRule(rule);
		record(actor, "PAYMENT_LIMIT_CHANGED", "Limit rule " + saved.getId() + " for "
				+ saved.getVerificationLevel());
	}

	@Transactional
	public void replacePromotion(UUID actor, Promotion promotion) {
		Objects.requireNonNull(actor, "actor must not be null");
		Promotion saved = configurations.replacePromotion(promotion);
		record(actor, "PROMOTION_CHANGED", "Promotion " + saved.getId() + " for biller " + saved.getBillerId());
	}

	private void record(UUID actor, String action, String reason) {
		audit.record(new AuditRecordCommand(actor, null, action, reason, clock.instant(),
				"configuration:" + UUID.randomUUID()));
	}
}
