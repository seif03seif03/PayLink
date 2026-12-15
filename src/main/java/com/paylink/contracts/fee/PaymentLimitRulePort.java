package com.paylink.contracts.fee;

import java.time.Instant;

import com.paylink.contracts.account.VerificationLevel;

/** Fees-owned boundary for effective payment-limit configuration. */
public interface PaymentLimitRulePort {
	PaymentLimitRule findRequired(VerificationLevel verificationLevel, Instant at);
}
