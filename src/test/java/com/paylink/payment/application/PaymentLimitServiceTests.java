package com.paylink.payment.application;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import java.math.BigDecimal;
import java.time.Clock;
import java.time.Instant;
import java.time.LocalDate;
import java.time.ZoneId;
import java.time.ZoneOffset;
import java.util.UUID;

import org.junit.jupiter.api.Test;
import com.paylink.contracts.account.AccountPort;
import com.paylink.contracts.account.AccountSnapshot;
import com.paylink.contracts.account.AccountStatus;
import com.paylink.contracts.account.AccountType;
import com.paylink.contracts.account.VerificationLevel;
import com.paylink.contracts.common.Money;
import com.paylink.contracts.fee.PaymentLimitRule;
import com.paylink.contracts.fee.PaymentLimitRulePort;
import com.paylink.contracts.payment.DailyPaymentLimitPort;

class PaymentLimitServiceTests {
	private static final UUID ACCOUNT_ID = UUID.randomUUID();
	private static final Instant NOW = Instant.parse("2026-12-13T22:15:00Z");
	private static final ZoneId CAIRO = ZoneId.of("Africa/Cairo");

	@Test
	void acceptsConfiguredMinimumAndMaximumAmounts() {
		Fixture fixture = new Fixture(VerificationLevel.BASIC, true);

		PaymentLimitDecision minimum = fixture.service.checkAndReserve(command("minimum", "5.00"));
		PaymentLimitDecision maximum = fixture.service.checkAndReserve(command("maximum", "10000.00"));

		assertTrue(minimum.permitted());
		assertTrue(maximum.permitted());
		verify(fixture.dailyLimits).reserve(eq(ACCOUNT_ID), eq("minimum"),
				 eq(money("5.00")), eq(money("5000.00")), eq(dayStart()), eq(dayEnd()));
		verify(fixture.dailyLimits).reserve(eq(ACCOUNT_ID), eq("maximum"),
				 eq(money("10000.00")), eq(money("5000.00")), eq(dayStart()), eq(dayEnd()));
	}

	@Test
	void rejectsBelowMinimumBeforeReservingDailyAmount() {
		Fixture fixture = new Fixture(VerificationLevel.BASIC, true);

		PaymentLimitDecision decision = fixture.service.checkAndReserve(command("below", "4.99"));

		assertFalse(decision.permitted());
		assertEquals("PAYMENT_BELOW_MINIMUM", decision.rejectionReason());
		verify(fixture.dailyLimits, never()).reserve(eq(ACCOUNT_ID), eq("below"),
				 org.mockito.ArgumentMatchers.any(), org.mockito.ArgumentMatchers.any(),
				 org.mockito.ArgumentMatchers.any(), org.mockito.ArgumentMatchers.any());
	}

	@Test
	void rejectsAboveMaximumBeforeReservingDailyAmount() {
		Fixture fixture = new Fixture(VerificationLevel.BASIC, true);

		PaymentLimitDecision decision = fixture.service.checkAndReserve(command("above", "10000.01"));

		assertFalse(decision.permitted());
		assertEquals("PAYMENT_ABOVE_MAXIMUM", decision.rejectionReason());
		verify(fixture.dailyLimits, never()).reserve(eq(ACCOUNT_ID), eq("above"),
				 org.mockito.ArgumentMatchers.any(), org.mockito.ArgumentMatchers.any(),
				 org.mockito.ArgumentMatchers.any(), org.mockito.ArgumentMatchers.any());
	}

	@Test
	void usesVerificationLevelConfigurationAndCairoBusinessDay() {
		Fixture fixture = new Fixture(VerificationLevel.VERIFIED, true);

		PaymentLimitDecision decision = fixture.service.checkAndReserve(command("verified", "200.00"));

		assertTrue(decision.permitted());
		verify(fixture.rules).findRequired(VerificationLevel.VERIFIED, NOW);
		verify(fixture.dailyLimits).reserve(eq(ACCOUNT_ID), eq("verified"),
				eq(money("200.00")), eq(money("30000.00")), eq(dayStart()), eq(dayEnd()));
	}

	@Test
	void rejectsWhenDailyReservationWouldExceedConfiguredLimit() {
		Fixture fixture = new Fixture(VerificationLevel.BASIC, false);

		PaymentLimitDecision decision = fixture.service.checkAndReserve(command("daily", "200.00"));

		assertFalse(decision.permitted());
		assertEquals("DAILY_LIMIT_EXCEEDED", decision.rejectionReason());
	}

	private Instant dayStart() {
		return LocalDate.ofInstant(NOW, CAIRO).atStartOfDay(CAIRO).toInstant();
	}

	private Instant dayEnd() {
		return LocalDate.ofInstant(NOW, CAIRO).plusDays(1).atStartOfDay(CAIRO).toInstant();
	}

	private PaymentLimitCommand command(String attemptId, String billAmount) {
		return new PaymentLimitCommand(ACCOUNT_ID, attemptId, money(billAmount));
	}

	private static Money money(String amount) {
		return Money.of(new BigDecimal(amount));
	}

	private static class Fixture {
		private final AccountPort accounts = mock(AccountPort.class);
		private final PaymentLimitRulePort rules = mock(PaymentLimitRulePort.class);
		private final DailyPaymentLimitPort dailyLimits = mock(DailyPaymentLimitPort.class);
		private final PaymentLimitService service;

		Fixture(VerificationLevel level, boolean reservationAccepted) {
			when(accounts.findRequired(ACCOUNT_ID)).thenReturn(new AccountSnapshot(ACCOUNT_ID,
					AccountType.CUSTOMER, AccountStatus.ACTIVE, level, null));
			when(rules.findRequired(level, NOW)).thenReturn(new PaymentLimitRule(
					money(level == VerificationLevel.BASIC ? "5000.00" : "30000.00"),
					money("5.00"), money("10000.00")));
			when(dailyLimits.reserve(org.mockito.ArgumentMatchers.any(),
					org.mockito.ArgumentMatchers.any(), org.mockito.ArgumentMatchers.any(),
					org.mockito.ArgumentMatchers.any(), org.mockito.ArgumentMatchers.any(),
					org.mockito.ArgumentMatchers.any())).thenReturn(reservationAccepted);
			service = new PaymentLimitService(accounts, rules, dailyLimits,
					Clock.fixed(NOW, ZoneOffset.UTC), CAIRO);
		}
	}
}
