package com.paylink.payment.domain;

import static org.junit.jupiter.api.Assertions.assertDoesNotThrow;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.stream.Stream;

import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.Arguments;
import org.junit.jupiter.params.provider.MethodSource;

import com.paylink.contracts.payment.PaymentStatus;

class PaymentStateMachineTests {

	@ParameterizedTest
	@MethodSource("allowedTransitions")
	void allowsOnlyDocumentedTransitions(PaymentStatus from, PaymentStatus to) {
		assertDoesNotThrow(() -> PaymentStateMachine.requireAllowed(from, to));
	}

	@ParameterizedTest
	@MethodSource("invalidTransitions")
	void rejectsUndocumentedTransitions(PaymentStatus from, PaymentStatus to) {
		assertThrows(InvalidPaymentTransitionException.class,
				() -> PaymentStateMachine.requireAllowed(from, to));
	}

	@ParameterizedTest
	@MethodSource("terminalStates")
	void identifiesTerminalStates(PaymentStatus status) {
		assertTrue(PaymentStateMachine.isTerminal(status));
	}

	@ParameterizedTest
	@MethodSource("nonTerminalStates")
	void identifiesNonTerminalStates(PaymentStatus status) {
		assertFalse(PaymentStateMachine.isTerminal(status));
	}

	private static Stream<Arguments> allowedTransitions() {
		return Stream.of(
				Arguments.of(PaymentStatus.INITIATED, PaymentStatus.FUNDS_HELD),
				Arguments.of(PaymentStatus.INITIATED, PaymentStatus.REJECTED),
				Arguments.of(PaymentStatus.FUNDS_HELD, PaymentStatus.SENT_TO_BILLER),
				Arguments.of(PaymentStatus.SENT_TO_BILLER, PaymentStatus.COMPLETED),
				Arguments.of(PaymentStatus.SENT_TO_BILLER, PaymentStatus.FAILED),
				Arguments.of(PaymentStatus.SENT_TO_BILLER, PaymentStatus.UNKNOWN),
				Arguments.of(PaymentStatus.UNKNOWN, PaymentStatus.COMPLETED),
				Arguments.of(PaymentStatus.UNKNOWN, PaymentStatus.FAILED),
				Arguments.of(PaymentStatus.FAILED, PaymentStatus.REFUNDED));
	}

	private static Stream<Arguments> invalidTransitions() {
		return Stream.of(
				Arguments.of(PaymentStatus.INITIATED, PaymentStatus.COMPLETED),
				Arguments.of(PaymentStatus.FUNDS_HELD, PaymentStatus.FAILED),
				Arguments.of(PaymentStatus.UNKNOWN, PaymentStatus.REFUNDED),
				Arguments.of(PaymentStatus.COMPLETED, PaymentStatus.FAILED),
				Arguments.of(PaymentStatus.REJECTED, PaymentStatus.FUNDS_HELD),
				Arguments.of(PaymentStatus.REFUNDED, PaymentStatus.COMPLETED));
	}

	private static Stream<Arguments> terminalStates() {
		return Stream.of(PaymentStatus.COMPLETED, PaymentStatus.REJECTED, PaymentStatus.REFUNDED)
				.map(Arguments::of);
	}

	private static Stream<Arguments> nonTerminalStates() {
		return Stream.of(PaymentStatus.INITIATED, PaymentStatus.FUNDS_HELD,
				PaymentStatus.SENT_TO_BILLER, PaymentStatus.FAILED, PaymentStatus.UNKNOWN)
				.map(Arguments::of);
	}
}
