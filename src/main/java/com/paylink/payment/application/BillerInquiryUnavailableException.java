package com.paylink.payment.application;

/** Indicates that a biller could not complete an inquiry. */
public class BillerInquiryUnavailableException extends RuntimeException {
	private static final long serialVersionUID = 1L;

	public BillerInquiryUnavailableException(String billerCode, Throwable cause) {
		super("Biller inquiry is unavailable for " + billerCode + "; retry the inquiry", cause);
	}
}
