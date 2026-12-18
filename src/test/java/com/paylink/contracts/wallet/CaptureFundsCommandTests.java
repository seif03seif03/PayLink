package com.paylink.contracts.wallet;

import static org.junit.jupiter.api.Assertions.assertDoesNotThrow;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;

import java.math.BigDecimal;
import java.util.UUID;

import org.junit.jupiter.api.Test;

import com.paylink.contracts.common.Money;

class CaptureFundsCommandTests {

	@Test
	void rejectsCommissionWithoutAnAgentAccount() {
		assertThrows(IllegalArgumentException.class, () -> new CaptureFundsCommand(
				UUID.randomUUID(), "capture-1", Money.of(new BigDecimal("10.00")),
				Money.of(new BigDecimal("2.50")), null, Money.of(new BigDecimal("1.00"))));
	}

	@Test
	void permitsZeroCommissionWithoutAnAgentAccount() {
		assertDoesNotThrow(() -> new CaptureFundsCommand(
				UUID.randomUUID(), "capture-1", Money.of(new BigDecimal("10.00")),
				Money.of(new BigDecimal("2.50")), null, Money.of(new BigDecimal("0.00"))));
	}

	@Test
	void rejectsCommissionThatWouldBeAnAdditionalCustomerDebit() {
		assertThrows(IllegalArgumentException.class, () -> new CaptureFundsCommand(
				UUID.randomUUID(), "capture-1", Money.of(new BigDecimal("10.00")),
				Money.of(new BigDecimal("2.50")), UUID.randomUUID(), Money.of(new BigDecimal("2.51"))));
	}

	@Test
	void reportsCustomerCaptureAsBillPlusFeeOnly() {
		CaptureFundsCommand command = new CaptureFundsCommand(UUID.randomUUID(), "capture-1",
				Money.of(new BigDecimal("10.00")), Money.of(new BigDecimal("2.50")),
				UUID.randomUUID(), Money.of(new BigDecimal("1.00")));

		assertEquals(new BigDecimal("12.50"), command.totalAmount().amount());
	}
}
