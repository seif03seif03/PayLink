package com.paylink.contracts.payment;

/** Indicates a quote cannot be used by this payment request. */
public class QuoteConsumptionException extends RuntimeException {
	private static final long serialVersionUID = 1L;

	private final Reason reason;

	public QuoteConsumptionException(Reason reason) {
		super(messageFor(reason));
		this.reason = reason;
	}

	public Reason reason() {
		return reason;
	}

	private static String messageFor(Reason reason) {
		return switch (reason) {
			case NOT_FOUND -> "Quote is unavailable";
			case EXPIRED -> "Quote has expired";
			case ALREADY_CONSUMED -> "Quote has already been used";
			case DETAILS_MISMATCH -> "Payment request does not match the quote";
		};
	}

	public enum Reason {
		NOT_FOUND,
		EXPIRED,
		ALREADY_CONSUMED,
		DETAILS_MISMATCH
	}
}
