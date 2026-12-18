package com.paylink.payment.domain;

import java.util.Objects;

import com.paylink.contracts.payment.PaymentStatus;

/** Resolves immutable lifecycle states and preserves the existing transition API. */
public final class PaymentStateMachine {
	private static final PaymentLifecycleState INITIATED = new PaymentLifecycleStates.Initiated();
	private static final PaymentLifecycleState FUNDS_HELD = new PaymentLifecycleStates.FundsHeld();
	private static final PaymentLifecycleState SENT_TO_BILLER = new PaymentLifecycleStates.SentToBiller();
	private static final PaymentLifecycleState UNKNOWN = new PaymentLifecycleStates.Unknown();
	private static final PaymentLifecycleState FAILED = new PaymentLifecycleStates.Failed();
	private static final PaymentLifecycleState COMPLETED = new PaymentLifecycleStates.Terminal(PaymentStatus.COMPLETED);
	private static final PaymentLifecycleState REJECTED = new PaymentLifecycleStates.Terminal(PaymentStatus.REJECTED);
	private static final PaymentLifecycleState REFUNDED = new PaymentLifecycleStates.Terminal(PaymentStatus.REFUNDED);

	private PaymentStateMachine() { }

	public static void requireAllowed(PaymentStatus from, PaymentStatus to) {
		stateFor(from).transitionTo(to);
	}

	public static boolean isTerminal(PaymentStatus status) {
		return stateFor(status).isTerminal();
	}

	static PaymentLifecycleState stateFor(PaymentStatus status) {
		return switch (Objects.requireNonNull(status, "status must not be null")) {
			case INITIATED -> INITIATED;
			case FUNDS_HELD -> FUNDS_HELD;
			case SENT_TO_BILLER -> SENT_TO_BILLER;
			case UNKNOWN -> UNKNOWN;
			case FAILED -> FAILED;
			case COMPLETED -> COMPLETED;
			case REJECTED -> REJECTED;
			case REFUNDED -> REFUNDED;
		};
	}
}
