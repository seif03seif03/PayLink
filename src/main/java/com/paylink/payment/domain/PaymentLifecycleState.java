package com.paylink.payment.domain;

import com.paylink.contracts.payment.PaymentStatus;

/** State-specific payment transition behavior; instances are immutable and shareable. */
interface PaymentLifecycleState {
	PaymentStatus status();

	PaymentLifecycleState transitionTo(PaymentStatus next);

	boolean isTerminal();
}
