package com.paylink.contracts.payment;

/** Implemented by Payment Processing for callback and reconciliation handoff. */
public interface PaymentResolutionPort {
	void resolve(PaymentResolution resolution);
}
