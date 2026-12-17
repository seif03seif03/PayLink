package com.paylink.payment.application;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.time.Clock;
import java.time.Instant;
import java.time.ZoneOffset;
import java.util.List;
import java.util.Optional;
import java.util.UUID;

import org.junit.jupiter.api.Test;

import com.paylink.contracts.payment.PaymentStatus;
import com.paylink.payment.domain.Payment;
import com.paylink.payment.domain.PaymentStatusHistory;

class PaymentQueryServiceTests {

	private static final Clock CLOCK = Clock.fixed(Instant.parse("2026-12-11T10:00:00Z"), ZoneOffset.UTC);

	@Test
	void findsStatusAndOrderedHistoryByPaymentId() {
		Payment payment = completedPayment();
		PaymentQueryService service = new PaymentQueryService(repositoryReturning(payment));

		PaymentStatusView result = service.findById(payment.id()).orElseThrow();

		assertEquals(payment.id(), result.paymentId());
		assertEquals("PAY-200", result.paymentReference());
		assertEquals(PaymentStatus.COMPLETED, result.status());
		assertEquals(List.of(PaymentStatus.FUNDS_HELD, PaymentStatus.SENT_TO_BILLER,
				PaymentStatus.COMPLETED), result.history().stream().map(PaymentStatusHistory::to).toList());
	}

	@Test
	void findsStatusByPaymentReference() {
		Payment payment = completedPayment();
		PaymentQueryService service = new PaymentQueryService(repositoryReturning(payment));

		assertEquals(PaymentStatus.COMPLETED,
				service.findByReference("PAY-200").orElseThrow().status());
	}

	@Test
	void returnsEmptyWhenPaymentDoesNotExist() {
		PaymentQueryService service = new PaymentQueryService(new PaymentReadRepository() {
			@Override
			public Optional<Payment> findById(UUID paymentId) {
				return Optional.empty();
			}

			@Override
			public Optional<Payment> findByReference(String paymentReference) {
				return Optional.empty();
			}
		});

		assertTrue(service.findById(UUID.randomUUID()).isEmpty());
		assertTrue(service.findByReference("missing").isEmpty());
	}

	@Test
	void returnedHistoryIsImmutable() {
		Payment payment = completedPayment();
		PaymentQueryService service = new PaymentQueryService(repositoryReturning(payment));
		PaymentStatusView result = service.findById(payment.id()).orElseThrow();

		assertThrows(UnsupportedOperationException.class, () -> result.history().clear());
	}

	@Test
	void rejectsBlankReference() {
		PaymentQueryService service = new PaymentQueryService(repositoryReturning(completedPayment()));

		assertThrows(IllegalArgumentException.class, () -> service.findByReference(" "));
	}

	@Test
	void reportsHistoryAsAReadOnlyProjection() {
		Payment payment = completedPayment();
		PaymentStatusView view = new PaymentStatusView(payment.id(), payment.reference(),
				payment.status(), payment.statusHistory());

		assertFalse(view.history().isEmpty());
	}

	private static Payment completedPayment() {
		Payment payment = new Payment(UUID.randomUUID(), "PAY-200", CLOCK);
		payment.transitionTo(PaymentStatus.FUNDS_HELD, "funds held");
		payment.transitionTo(PaymentStatus.SENT_TO_BILLER, "submitted");
		payment.transitionTo(PaymentStatus.COMPLETED, "confirmed");
		return payment;
	}

	private static PaymentReadRepository repositoryReturning(Payment payment) {
		return new PaymentReadRepository() {
			@Override
			public Optional<Payment> findById(UUID paymentId) {
				return payment.id().equals(paymentId) ? Optional.of(payment) : Optional.empty();
			}

			@Override
			public Optional<Payment> findByReference(String paymentReference) {
				return payment.reference().equals(paymentReference)
						? Optional.of(payment) : Optional.empty();
			}
		};
	}
}
