package com.paylink.payment.application;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

import java.math.BigDecimal;
import java.util.HashSet;
import java.util.Set;
import java.util.UUID;

import org.junit.jupiter.api.Test;

import com.paylink.contracts.common.Money;
import com.paylink.contracts.fee.FeeCalculator;
import com.paylink.contracts.payment.DailyPaymentLimitPort;
import com.paylink.contracts.wallet.CaptureFundsCommand;
import com.paylink.contracts.wallet.HoldFundsCommand;
import com.paylink.contracts.wallet.HoldResult;
import com.paylink.contracts.wallet.ReleaseFundsCommand;
import com.paylink.contracts.wallet.WalletBalance;
import com.paylink.contracts.wallet.WalletPort;

class PaymentFundingWalletPortIntegrationTests {
	@Test
	void repeatedCaptureAndReleaseCommandsCauseOneWalletEffectPerStableOperationId() {
		IdempotentWallet wallet = new IdempotentWallet();
		FeeCalculator fees = mock(FeeCalculator.class);
		when(fees.agentCommission(money("2.50"))).thenReturn(money("1.00"));
		PaymentFundingService service = new PaymentFundingService(wallet, new NoOpDailyLimitPort(), fees);
		PaymentFundingCommand completedPayment = new PaymentFundingCommand(UUID.randomUUID(), UUID.randomUUID(),
				UUID.randomUUID(), money("100.00"), money("2.50"));
		PaymentFundingCommand failedPayment = new PaymentFundingCommand(UUID.randomUUID(), UUID.randomUUID(),
				UUID.randomUUID(), money("100.00"), money("2.50"));

		assertTrue(service.hold(completedPayment).held());
		service.capture(completedPayment);
		service.capture(completedPayment);
		assertTrue(service.hold(failedPayment).held());
		service.release(failedPayment, "BILLER_DECLINED");
		service.release(failedPayment, "BILLER_DECLINED");

		assertEquals(2, wallet.holdEffects);
		assertEquals(1, wallet.captureEffects);
		assertEquals(1, wallet.releaseEffects);
		assertEquals(Set.of(completedPayment.paymentId() + ":hold",
				completedPayment.paymentId() + ":capture", failedPayment.paymentId() + ":hold",
				failedPayment.paymentId() + ":release"), wallet.operationIds);
	}

	private static Money money(String amount) {
		return Money.of(new BigDecimal(amount));
	}

	private static final class IdempotentWallet implements WalletPort {
		private final Set<String> operationIds = new HashSet<>();
		private int holdEffects;
		private int captureEffects;
		private int releaseEffects;

		@Override
		public WalletBalance balanceOf(UUID accountId) {
			throw new UnsupportedOperationException();
		}

		@Override
		public HoldResult hold(HoldFundsCommand command) {
			if (operationIds.add(command.operationId())) {
				holdEffects++;
			}
			return new HoldResult(command.paymentId(), true, null);
		}

		@Override
		public void capture(CaptureFundsCommand command) {
			if (operationIds.add(command.operationId())) {
				captureEffects++;
			}
		}

		@Override
		public void release(ReleaseFundsCommand command) {
			if (operationIds.add(command.operationId())) {
				releaseEffects++;
			}
		}
	}

	private static final class NoOpDailyLimitPort implements DailyPaymentLimitPort {
		@Override
		public boolean reserve(UUID accountId, String operationId, Money billAmount,
				Money dailyLimit, java.time.Instant businessDayStart,
				java.time.Instant nextBusinessDayStart) {
			throw new UnsupportedOperationException();
		}

		@Override
		public void release(String operationId) {
		}

		@Override
		public void commit(String operationId) {
		}
	}
}
