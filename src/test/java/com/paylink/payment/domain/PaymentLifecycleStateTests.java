package com.paylink.payment.domain;

import static org.junit.jupiter.api.Assertions.assertDoesNotThrow;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import com.paylink.contracts.payment.PaymentStatus;
import java.util.Set;
import org.junit.jupiter.api.Test;

class PaymentLifecycleStateTests {
	@Test
	void onlyTheNineDocumentedTransitionsAreAllowedAcrossAllStatusPairs() {
		Set<String> allowed = Set.of("INITIATED:FUNDS_HELD", "INITIATED:REJECTED",
				"FUNDS_HELD:SENT_TO_BILLER", "SENT_TO_BILLER:COMPLETED", "SENT_TO_BILLER:FAILED",
				"SENT_TO_BILLER:UNKNOWN", "UNKNOWN:COMPLETED", "UNKNOWN:FAILED", "FAILED:REFUNDED");
		for (PaymentStatus from : PaymentStatus.values()) {
			for (PaymentStatus to : PaymentStatus.values()) {
				if (allowed.contains(from + ":" + to)) {
					assertDoesNotThrow(() -> PaymentStateMachine.requireAllowed(from, to));
				} else {
					assertThrows(InvalidPaymentTransitionException.class,
							() -> PaymentStateMachine.requireAllowed(from, to));
				}
			}
		}
	}

	@Test
	void unknownStateKeepsThePaymentNonterminalUntilDefinitiveEvidence() {
		PaymentLifecycleState unknown = PaymentStateMachine.stateFor(PaymentStatus.UNKNOWN);
		assertEquals(PaymentStatus.UNKNOWN, unknown.status());
		assertFalse(unknown.isTerminal());
		assertThrows(InvalidPaymentTransitionException.class,
				() -> unknown.transitionTo(PaymentStatus.REFUNDED));
		assertEquals(PaymentStatus.COMPLETED, unknown.transitionTo(PaymentStatus.COMPLETED).status());
		assertEquals(PaymentStatus.FAILED, unknown.transitionTo(PaymentStatus.FAILED).status());
	}

	@Test
	void failedStateRequiresReleaseBeforeRefundAndRefundedIsTerminal() {
		PaymentLifecycleState failed = PaymentStateMachine.stateFor(PaymentStatus.FAILED);
		assertFalse(failed.isTerminal());
		PaymentLifecycleState refunded = failed.transitionTo(PaymentStatus.REFUNDED);
		assertTrue(refunded.isTerminal());
		assertThrows(InvalidPaymentTransitionException.class,
				() -> refunded.transitionTo(PaymentStatus.COMPLETED));
	}
}
