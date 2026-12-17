package com.paylink.payment.domain;

import java.util.EnumMap;
import java.util.EnumSet;
import java.util.Map;
import java.util.Set;

import com.paylink.contracts.payment.PaymentStatus;

/** Enforces the complete payment lifecycle and rejects every undocumented transition. */
public final class PaymentStateMachine {

	private static final Map<PaymentStatus, Set<PaymentStatus>> ALLOWED_TRANSITIONS = allowedTransitions();

	private PaymentStateMachine() {
	}

	public static void requireAllowed(PaymentStatus from, PaymentStatus to) {
		if (!ALLOWED_TRANSITIONS.getOrDefault(from, Set.of()).contains(to)) {
			throw new InvalidPaymentTransitionException(from, to);
		}
	}

	public static boolean isTerminal(PaymentStatus status) {
		return !ALLOWED_TRANSITIONS.containsKey(status);
	}

	private static Map<PaymentStatus, Set<PaymentStatus>> allowedTransitions() {
		Map<PaymentStatus, Set<PaymentStatus>> transitions = new EnumMap<>(PaymentStatus.class);
		transitions.put(PaymentStatus.INITIATED, EnumSet.of(PaymentStatus.FUNDS_HELD, PaymentStatus.REJECTED));
		transitions.put(PaymentStatus.FUNDS_HELD, EnumSet.of(PaymentStatus.SENT_TO_BILLER));
		transitions.put(PaymentStatus.SENT_TO_BILLER,
				EnumSet.of(PaymentStatus.COMPLETED, PaymentStatus.FAILED, PaymentStatus.UNKNOWN));
		transitions.put(PaymentStatus.UNKNOWN, EnumSet.of(PaymentStatus.COMPLETED, PaymentStatus.FAILED));
		transitions.put(PaymentStatus.FAILED, EnumSet.of(PaymentStatus.REFUNDED));
		return Map.copyOf(transitions);
	}
}
