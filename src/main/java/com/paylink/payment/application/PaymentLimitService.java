package com.paylink.payment.application;

import java.time.Clock;
import java.time.Instant;
import java.time.LocalDate;
import java.time.ZoneId;
import java.util.Objects;

import org.springframework.stereotype.Service;
import org.springframework.beans.factory.annotation.Autowired;

import com.paylink.contracts.account.AccountPort;
import com.paylink.contracts.account.AccountSnapshot;
import com.paylink.contracts.account.AccountStatus;
import com.paylink.contracts.fee.PaymentLimitRule;
import com.paylink.contracts.fee.PaymentLimitRulePort;
import com.paylink.contracts.payment.DailyPaymentLimitPort;

/** Applies configured single-payment limits and reserves Cairo-day capacity before a wallet hold. */
@Service
public class PaymentLimitService {
	private static final ZoneId BUSINESS_ZONE = ZoneId.of("Africa/Cairo");

	private final AccountPort accountPort;
	private final PaymentLimitRulePort limitRulePort;
	private final DailyPaymentLimitPort dailyPaymentLimitPort;
	private final Clock clock;
	private final ZoneId businessZone;

	@Autowired
	public PaymentLimitService(AccountPort accountPort, PaymentLimitRulePort limitRulePort,
			DailyPaymentLimitPort dailyPaymentLimitPort, Clock clock) {
		this(accountPort, limitRulePort, dailyPaymentLimitPort, clock, BUSINESS_ZONE);
	}

	PaymentLimitService(AccountPort accountPort, PaymentLimitRulePort limitRulePort,
			DailyPaymentLimitPort dailyPaymentLimitPort, Clock clock, ZoneId businessZone) {
		this.accountPort = Objects.requireNonNull(accountPort, "accountPort must not be null");
		this.limitRulePort = Objects.requireNonNull(limitRulePort,
				"limitRulePort must not be null");
		this.dailyPaymentLimitPort = Objects.requireNonNull(dailyPaymentLimitPort,
				"dailyPaymentLimitPort must not be null");
		this.clock = Objects.requireNonNull(clock, "clock must not be null");
		this.businessZone = Objects.requireNonNull(businessZone, "businessZone must not be null");
	}

	public PaymentLimitDecision checkAndReserve(PaymentLimitCommand command) {
		Objects.requireNonNull(command, "command must not be null");
		AccountSnapshot account = Objects.requireNonNull(
				accountPort.findRequired(command.accountId()), "account port returned no account");
		if (!command.accountId().equals(account.accountId())) {
			throw new IllegalStateException("Account port returned a different account");
		}
		if (account.status() != AccountStatus.ACTIVE) {
			return PaymentLimitDecision.deny(account.status() == AccountStatus.BLOCKED
					? "ACCOUNT_BLOCKED" : "ACCOUNT_CLOSED");
		}

		Instant now = clock.instant();
		PaymentLimitRule rule = Objects.requireNonNull(limitRulePort.findRequired(
				account.verificationLevel(), now), "payment limit port returned no rule");
		if (command.billAmount().amount().compareTo(rule.minimumPayment().amount()) < 0) {
			return PaymentLimitDecision.deny("PAYMENT_BELOW_MINIMUM");
		}
		if (command.billAmount().amount().compareTo(rule.maximumPayment().amount()) > 0) {
			return PaymentLimitDecision.deny("PAYMENT_ABOVE_MAXIMUM");
		}

		LocalDate businessDate = LocalDate.ofInstant(now, businessZone);
		Instant dayStart = businessDate.atStartOfDay(businessZone).toInstant();
		Instant nextDayStart = businessDate.plusDays(1).atStartOfDay(businessZone).toInstant();
		boolean reserved = dailyPaymentLimitPort.reserve(command.accountId(),
				command.paymentAttemptId(), command.billAmount(), rule.dailyLimit(), dayStart,
				nextDayStart);
		return reserved ? PaymentLimitDecision.allow()
				: PaymentLimitDecision.deny("DAILY_LIMIT_EXCEEDED");
	}
}
