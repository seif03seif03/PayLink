package com.paylink.payment.domain;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;

import java.time.Clock;
import java.time.Instant;
import java.time.ZoneOffset;
import java.util.UUID;

import org.junit.jupiter.api.Test;

import com.paylink.contracts.payment.PaymentStatus;

class PaymentTests {

	private static final Clock CLOCK = Clock.fixed(Instant.parse("2026-12-09T10:00:00Z"), ZoneOffset.UTC);

	@Test
	void recordsEveryValidStateTransitionInOrder() {
		Payment payment = new Payment(UUID.randomUUID(), "PAY-100", CLOCK);

		payment.transitionTo(PaymentStatus.FUNDS_HELD, "funds held");
		payment.transitionTo(PaymentStatus.SENT_TO_BILLER, "submitted");
		payment.transitionTo(PaymentStatus.UNKNOWN, "timeout");

		assertEquals(PaymentStatus.UNKNOWN, payment.status());
		assertEquals(3, payment.statusHistory().size());
		assertEquals(PaymentStatus.FUNDS_HELD, payment.statusHistory().getFirst().to());
		assertEquals(Instant.now(CLOCK), payment.statusHistory().getFirst().changedAt());
	}

	@Test
	void doesNotRecordAnInvalidTransition() {
		Payment payment = new Payment(UUID.randomUUID(), "PAY-100", CLOCK);

		assertThrows(InvalidPaymentTransitionException.class,
				() -> payment.transitionTo(PaymentStatus.COMPLETED, "invalid"));

		assertEquals(PaymentStatus.INITIATED, payment.status());
		assertEquals(0, payment.statusHistory().size());
	}
}
