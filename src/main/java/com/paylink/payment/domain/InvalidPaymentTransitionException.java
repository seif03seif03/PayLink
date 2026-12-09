package com.paylink.payment.domain;

import com.paylink.contracts.payment.PaymentStatus;

public class InvalidPaymentTransitionException extends IllegalStateException {

	public InvalidPaymentTransitionException(PaymentStatus from, PaymentStatus to) {
		super("payment cannot transition from " + from + " to " + to);
	}
}
