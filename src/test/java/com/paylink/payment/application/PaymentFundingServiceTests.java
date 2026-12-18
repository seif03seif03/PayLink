package com.paylink.payment.application;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.ArgumentMatchers.argThat;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.inOrder;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import java.math.BigDecimal;
import java.util.UUID;

import org.junit.jupiter.api.Test;

import com.paylink.contracts.common.Money;
import com.paylink.contracts.fee.FeeCalculator;
import com.paylink.contracts.payment.DailyPaymentLimitPort;
import com.paylink.contracts.biller.ProviderOutcomeType;
import com.paylink.contracts.wallet.HoldResult;
import com.paylink.contracts.wallet.WalletPort;

class PaymentFundingServiceTests {
	private static final UUID ACCOUNT_ID = UUID.randomUUID();
	private static final UUID AGENT_ID = UUID.randomUUID();
	private static final UUID PAYMENT_ID = UUID.randomUUID();

	@Test
	void agentHoldsTheExactQuoteTotalFromTheirOwnWallet() {
		Fixture fixture = new Fixture();
		when(fixture.wallet.hold(org.mockito.ArgumentMatchers.any()))
				.thenReturn(new HoldResult(UUID.randomUUID(), true, null));

		PaymentFundingDecision decision = fixture.service.hold(command());

		assertTrue(decision.held());
		verify(fixture.wallet).hold(argThat(hold -> hold.accountId().equals(AGENT_ID)
				&& hold.paymentId().equals(PAYMENT_ID) && hold.amount().equals(money("102.50"))
				&& hold.operationId().equals(PAYMENT_ID + ":hold")));
		verify(fixture.dailyLimits, never()).release(PAYMENT_ID.toString());
	}

	@Test
	void directPaymentUsesTheCustomerWalletAndPaysNoCommission() {
		Fixture fixture = new Fixture();
		var direct = new PaymentFundingCommand(ACCOUNT_ID, PAYMENT_ID, null, money("100"), money("2.50"));
		when(fixture.wallet.hold(org.mockito.ArgumentMatchers.any()))
				.thenReturn(new HoldResult(UUID.randomUUID(), true, null));

		assertTrue(fixture.service.hold(direct).held());
		fixture.service.capture(direct);

		verify(fixture.wallet).hold(argThat(hold -> ACCOUNT_ID.equals(hold.accountId())));
		verify(fixture.wallet).capture(argThat(capture -> capture.agentAccountId() == null
				&& money("0").equals(capture.agentCommission())));
	}

	@Test
	void releasesTheLimitReservationWhenTheWalletRefusesTheHold() {
		Fixture fixture = new Fixture();
		when(fixture.wallet.hold(org.mockito.ArgumentMatchers.any()))
				.thenReturn(HoldResult.rejected("INSUFFICIENT_FUNDS"));

		PaymentFundingDecision decision = fixture.service.hold(command());

		assertFalse(decision.held());
		assertEquals("INSUFFICIENT_FUNDS", decision.rejectionReason());
		verify(fixture.dailyLimits).release(PAYMENT_ID.toString());
	}

	@Test
	void completionCommitsLimitBeforeCapturingWallet() {
		Fixture fixture = new Fixture();

		fixture.service.capture(command());

		verify(fixture.wallet).capture(argThat(capture -> capture.paymentId().equals(PAYMENT_ID)
				&& capture.operationId().equals(PAYMENT_ID + ":capture")
				&& capture.billAmount().equals(money("100.00"))
				&& capture.feeAmount().equals(money("2.50")) && capture.agentAccountId().equals(AGENT_ID)
				&& capture.agentCommission().equals(money("1.00"))));
		verify(fixture.dailyLimits).commit(PAYMENT_ID.toString());
		var order = inOrder(fixture.dailyLimits, fixture.wallet);
		order.verify(fixture.dailyLimits).commit(PAYMENT_ID.toString());
		order.verify(fixture.wallet).capture(org.mockito.ArgumentMatchers.any());
	}

	@Test
	void definitiveFailureReleasesOnceThroughTheStableWalletOperationAndFreesLimit() {
		Fixture fixture = new Fixture();

		fixture.service.release(command(), "BILLER_DECLINED");

		verify(fixture.wallet).release(argThat(release ->
				release.paymentId().equals(PAYMENT_ID) && release.operationId().equals(PAYMENT_ID + ":release")
					&& release.reason().equals("BILLER_DECLINED")));
		verify(fixture.dailyLimits).release(PAYMENT_ID.toString());
		var order = inOrder(fixture.dailyLimits, fixture.wallet);
		order.verify(fixture.dailyLimits).release(PAYMENT_ID.toString());
		order.verify(fixture.wallet).release(org.mockito.ArgumentMatchers.any());
	}

	@Test
	void completedOutcomeCapturesAndFailedOutcomeReleasesWhilePendingOutcomesKeepTheHold() {
		Fixture fixture = new Fixture();

		fixture.service.applyDefinitiveOutcome(command(), ProviderOutcomeType.COMPLETED, null);
		fixture.service.applyDefinitiveOutcome(command(), ProviderOutcomeType.FAILED,
				"BILLER_DECLINED");
		fixture.service.applyDefinitiveOutcome(command(), ProviderOutcomeType.PENDING, null);
		fixture.service.applyDefinitiveOutcome(command(), ProviderOutcomeType.UNKNOWN, null);

		verify(fixture.wallet).capture(org.mockito.ArgumentMatchers.any());
		verify(fixture.wallet).release(org.mockito.ArgumentMatchers.any());
		verify(fixture.dailyLimits).commit(PAYMENT_ID.toString());
		verify(fixture.dailyLimits).release(PAYMENT_ID.toString());
	}

	private PaymentFundingCommand command() {
		return new PaymentFundingCommand(ACCOUNT_ID, PAYMENT_ID, AGENT_ID, money("100.00"),
				money("2.50"));
	}

	private static Money money(String amount) {
		return Money.of(new BigDecimal(amount));
	}

	private static final class Fixture {
		private final WalletPort wallet = mock(WalletPort.class);
		private final DailyPaymentLimitPort dailyLimits = mock(DailyPaymentLimitPort.class);
		private final FeeCalculator fees = mock(FeeCalculator.class);
		private final PaymentFundingService service = new PaymentFundingService(wallet, dailyLimits, fees);

		private Fixture() {
			when(fees.agentCommission(money("2.50"))).thenReturn(money("1.00"));
		}
	}
}
