package com.paylink.payment.domain;

import java.time.Clock;
import java.time.Instant;
import java.util.ArrayList;
import java.util.List;
import java.util.Objects;
import java.util.UUID;

import com.paylink.contracts.payment.PaymentStatus;

/** Payment aggregate with a validated transition history. */
public final class Payment {

	private final UUID id;
	private final String reference;
	private final Clock clock;
	private final List<PaymentStatusHistory> statusHistory = new ArrayList<>();
	private PaymentLifecycleState state = PaymentStateMachine.stateFor(PaymentStatus.INITIATED);

	public Payment(UUID id, String reference, Clock clock) {
		this.id = Objects.requireNonNull(id, "id must not be null");
		this.reference = requireReference(reference);
		this.clock = Objects.requireNonNull(clock, "clock must not be null");
	}

	public UUID id() {
		return id;
	}

	public String reference() {
		return reference;
	}

	public PaymentStatus status() {
		return state.status();
	}

	public List<PaymentStatusHistory> statusHistory() {
		return List.copyOf(statusHistory);
	}

	public void transitionTo(PaymentStatus nextStatus, String reason) {
		transitionAt(nextStatus, reason, clock.instant());
	}

	public void transitionAt(PaymentStatus nextStatus, String reason, Instant changedAt) {
		Objects.requireNonNull(nextStatus, "nextStatus must not be null");
		PaymentStatus previousStatus = state.status();
		PaymentLifecycleState nextState = state.transitionTo(nextStatus);
		state = nextState;
		statusHistory.add(new PaymentStatusHistory(previousStatus, nextStatus, reason, changedAt));
	}

	private static String requireReference(String reference) {
		if (reference == null || reference.isBlank()) {
			throw new IllegalArgumentException("reference must not be blank");
		}
		return reference;
	}
}
