package com.paylink.payment.domain;

import com.paylink.contracts.payment.PaymentStatus;

/** Immutable State implementations for the payment lifecycle. */
final class PaymentLifecycleStates {
	private PaymentLifecycleStates() { }

	private abstract static class BaseState implements PaymentLifecycleState {
		private final PaymentStatus status;

		BaseState(PaymentStatus status) { this.status = status; }

		@Override
		public final PaymentStatus status() { return status; }

		@Override
		public boolean isTerminal() { return false; }

		final PaymentLifecycleState reject(PaymentStatus next) {
			throw new InvalidPaymentTransitionException(status, next);
		}
	}

	static final class Initiated extends BaseState {
		Initiated() { super(PaymentStatus.INITIATED); }

		@Override
		public PaymentLifecycleState transitionTo(PaymentStatus next) {
			if (next == PaymentStatus.FUNDS_HELD || next == PaymentStatus.REJECTED) {
				return PaymentStateMachine.stateFor(next);
			}
			return reject(next);
		}
	}

	static final class FundsHeld extends BaseState {
		FundsHeld() { super(PaymentStatus.FUNDS_HELD); }

		@Override
		public PaymentLifecycleState transitionTo(PaymentStatus next) {
			if (next == PaymentStatus.SENT_TO_BILLER) {
				return PaymentStateMachine.stateFor(next);
			}
			return reject(next);
		}
	}

	static final class SentToBiller extends BaseState {
		SentToBiller() { super(PaymentStatus.SENT_TO_BILLER); }

		@Override
		public PaymentLifecycleState transitionTo(PaymentStatus next) {
			if (next == PaymentStatus.COMPLETED || next == PaymentStatus.FAILED || next == PaymentStatus.UNKNOWN) {
				return PaymentStateMachine.stateFor(next);
			}
			return reject(next);
		}
	}

	static final class Unknown extends BaseState {
		Unknown() { super(PaymentStatus.UNKNOWN); }

		@Override
		public PaymentLifecycleState transitionTo(PaymentStatus next) {
			if (next == PaymentStatus.COMPLETED || next == PaymentStatus.FAILED) {
				return PaymentStateMachine.stateFor(next);
			}
			return reject(next);
		}
	}

	static final class Failed extends BaseState {
		Failed() { super(PaymentStatus.FAILED); }

		@Override
		public PaymentLifecycleState transitionTo(PaymentStatus next) {
			if (next == PaymentStatus.REFUNDED) {
				return PaymentStateMachine.stateFor(next);
			}
			return reject(next);
		}
	}

	static final class Terminal extends BaseState {
		Terminal(PaymentStatus status) { super(status); }

		@Override
		public boolean isTerminal() { return true; }

		@Override
		public PaymentLifecycleState transitionTo(PaymentStatus next) { return reject(next); }
	}
}
