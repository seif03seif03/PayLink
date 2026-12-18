package com.paylink.payment.application;

import java.math.BigDecimal;
import java.util.Objects;

import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import com.paylink.contracts.biller.ProviderOutcomeType;
import com.paylink.contracts.common.Money;
import com.paylink.contracts.fee.FeeCalculator;
import com.paylink.contracts.payment.DailyPaymentLimitPort;
import com.paylink.contracts.wallet.CaptureFundsCommand;
import com.paylink.contracts.wallet.HoldFundsCommand;
import com.paylink.contracts.wallet.HoldResult;
import com.paylink.contracts.wallet.ReleaseFundsCommand;
import com.paylink.contracts.wallet.WalletPort;

/** Applies idempotent wallet commands using only the immutable amounts from the quote. */
@Service
public class PaymentFundingService {
	private final WalletPort walletPort;
	private final DailyPaymentLimitPort dailyPaymentLimitPort;
	private final FeeCalculator fees;

	public PaymentFundingService(WalletPort walletPort,
			DailyPaymentLimitPort dailyPaymentLimitPort, FeeCalculator fees) {
		this.fees = Objects.requireNonNull(fees);
		this.walletPort = Objects.requireNonNull(walletPort, "walletPort must not be null");
		this.dailyPaymentLimitPort = Objects.requireNonNull(dailyPaymentLimitPort,
				"dailyPaymentLimitPort must not be null");
	}

	public PaymentFundingDecision hold(PaymentFundingCommand command) {
		Objects.requireNonNull(command, "command must not be null");
		HoldResult result = Objects.requireNonNull(walletPort.hold(new HoldFundsCommand(
				command.payerAccountId(), command.paymentId(), command.totalAmount(),
				operationId(command, "hold"))), "wallet returned no hold result");
		if (result.held()) {
			return PaymentFundingDecision.approved();
		}
		dailyPaymentLimitPort.release(command.paymentId().toString());
		return PaymentFundingDecision.rejected(result.rejectionReason());
	}

	@Transactional
	public void capture(PaymentFundingCommand command) {
		Objects.requireNonNull(command, "command must not be null");
		// Initiation reserves the limit before locking the wallet; settlement must use the same order.
		dailyPaymentLimitPort.commit(command.paymentId().toString());
		walletPort.capture(new CaptureFundsCommand(command.paymentId(), operationId(command, "capture"),
				command.billAmount(), command.feeAmount(), command.agentAccountId(),
				agentCommission(command)));
	}

	@Transactional
	public void release(PaymentFundingCommand command, String reason) {
		Objects.requireNonNull(command, "command must not be null");
		dailyPaymentLimitPort.release(command.paymentId().toString());
		walletPort.release(new ReleaseFundsCommand(command.paymentId(), operationId(command, "release"),
				reason));
	}

	/** Applies only definitive provider evidence; pending and unknown outcomes retain the hold. */
	@Transactional
	public void applyDefinitiveOutcome(PaymentFundingCommand command, ProviderOutcomeType outcome,
			String reason) {
		Objects.requireNonNull(command, "command must not be null");
		Objects.requireNonNull(outcome, "outcome must not be null");
		switch (outcome) {
			case COMPLETED -> capture(command);
			case FAILED -> release(command, reason);
			case PENDING, UNKNOWN -> {
				// The biller's final result remains unknown, so its hold and limit reservation remain.
			}
		}
	}

	private Money agentCommission(PaymentFundingCommand command) {
		return command.agentAccountId() == null ? Money.of(BigDecimal.ZERO)
				: fees.agentCommission(command.feeAmount());
	}

	private static String operationId(PaymentFundingCommand command, String operation) {
		return command.paymentId() + ":" + operation;
	}
}
