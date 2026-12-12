package com.paylink.payment.application;

import java.util.UUID;

/** Indicates that the biller returned an amount outside its configured service range. */
public class BillAmountOutsideServiceRangeException extends RuntimeException {
	private static final long serialVersionUID = 1L;

	public BillAmountOutsideServiceRangeException(UUID serviceId) {
		super("Biller inquiry amount is outside the configured range for service " + serviceId);
	}
}
