package com.paylink.desktop;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.math.BigDecimal;
import org.junit.jupiter.api.Test;

class PaymentWorkflowTest {

	@Test
	void requiresServiceAndValidAccountBeforeInquiry() {
		PaymentWorkflow workflow = new PaymentWorkflow(new BigDecimal("500.00"));

		assertThrows(IllegalStateException.class, () -> workflow.lookup("123456"));
		workflow.selectService(PaymentWorkflow.Service.ELECTRICITY);
		assertThrows(IllegalArgumentException.class, () -> workflow.lookup("12A"));
		assertThrows(IllegalArgumentException.class, () -> workflow.lookup("1234"));
	}

	@Test
	void lookupCreatesQuoteAndConfirmDeductsBalanceOnce() {
		PaymentWorkflow workflow = new PaymentWorkflow(new BigDecimal("500.00"));
		workflow.selectService(PaymentWorkflow.Service.ELECTRICITY);

		PaymentWorkflow.Quote quote = workflow.lookup("12345678");

		assertEquals(new BigDecimal("385.50"), quote.amount());
		assertEquals("12345678", quote.accountNumber());
		PaymentWorkflow.Receipt receipt = workflow.confirmPayment();
		assertEquals(new BigDecimal("114.50"), receipt.remainingBalance());
		assertEquals(receipt, workflow.lastReceipt());
		assertThrows(IllegalStateException.class, workflow::confirmPayment);
		assertEquals(new BigDecimal("114.50"), workflow.balance());
	}

	@Test
	void cannotConfirmWithoutQuoteOrWithInsufficientBalance() {
		PaymentWorkflow empty = new PaymentWorkflow(new BigDecimal("500.00"));
		assertThrows(IllegalStateException.class, empty::confirmPayment);

		PaymentWorkflow poor = new PaymentWorkflow(new BigDecimal("100.00"));
		poor.selectService(PaymentWorkflow.Service.ELECTRICITY);
		poor.lookup("12345678");
		assertThrows(IllegalStateException.class, poor::confirmPayment);
		assertEquals(new BigDecimal("100.00"), poor.balance());
		assertTrue(poor.lastReceipt() == null);
	}

	@Test
	void changingServiceOrSubmittingBadAccountInvalidatesThePreviousQuote() {
		PaymentWorkflow workflow = new PaymentWorkflow(new BigDecimal("500.00"));
		workflow.selectService(PaymentWorkflow.Service.ELECTRICITY);
		workflow.lookup("12345678");
		workflow.selectService(PaymentWorkflow.Service.WATER);
		assertThrows(IllegalStateException.class, workflow::confirmPayment);

		workflow.lookup("87654321");
		assertThrows(IllegalArgumentException.class, () -> workflow.lookup("12"));
		assertThrows(IllegalStateException.class, workflow::confirmPayment);
	}

	@Test
	void everyServiceSelectionCanBeLookedUp() {
		PaymentWorkflow workflow = new PaymentWorkflow(new BigDecimal("500.00"));
		for (PaymentWorkflow.Service service : PaymentWorkflow.Service.values()) {
			workflow.selectService(service);
			assertEquals(service, workflow.lookup("12345678").service());
		}
	}

	@Test
	void balanceVisibilityToggleShowsAndMasksTheAmount() {
		BalanceVisibility visibility = new BalanceVisibility();
		assertTrue(visibility.isVisible());
		assertEquals("٢٬٤٥٠ ج.م", visibility.present("٢٬٤٥٠ ج.م"));

		assertEquals(false, visibility.toggle());
		assertEquals("•••••• ج.م", visibility.present("٢٬٤٥٠ ج.م"));
		assertEquals(true, visibility.toggle());
		assertEquals("٢٬٤٥٠ ج.م", visibility.present("٢٬٤٥٠ ج.م"));
	}
}
