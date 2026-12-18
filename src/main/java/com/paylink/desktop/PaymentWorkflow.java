package com.paylink.desktop;

import java.math.BigDecimal;
import java.util.Objects;

/** Small, deterministic demo workflow used by the desktop preview. */
public final class PaymentWorkflow {

	private static final BigDecimal DEMO_BILL_AMOUNT = new BigDecimal("385.50");
	private BigDecimal balance;
	private Service selectedService;
	private Quote activeQuote;
	private Receipt lastReceipt;

	public PaymentWorkflow(BigDecimal startingBalance) {
		if (startingBalance == null || startingBalance.signum() < 0) {
			throw new IllegalArgumentException("Starting balance must be non-negative");
		}
		balance = startingBalance.setScale(2);
	}

	public void selectService(Service service) {
		selectedService = Objects.requireNonNull(service, "service");
		activeQuote = null;
	}

	public Quote lookup(String accountNumber) {
		activeQuote = null;
		if (selectedService == null) {
			throw new IllegalStateException("Choose a bill service first");
		}
		if (accountNumber == null || !accountNumber.matches("[0-9]{6,20}")) {
			throw new IllegalArgumentException("Enter an account number from 6 to 20 digits");
		}
		activeQuote = new Quote(selectedService, accountNumber, DEMO_BILL_AMOUNT);
		lastReceipt = null;
		return activeQuote;
	}

	public Receipt confirmPayment() {
		if (activeQuote == null) {
			throw new IllegalStateException("Look up a bill before confirming payment");
		}
		if (balance.compareTo(activeQuote.amount()) < 0) {
			throw new IllegalStateException("Wallet balance is too low for this bill");
		}
		balance = balance.subtract(activeQuote.amount()).setScale(2);
		lastReceipt = new Receipt(activeQuote, balance, "PL-DEMO-2026-001");
		activeQuote = null;
		return lastReceipt;
	}

	public BigDecimal balance() {
		return balance;
	}

	public Receipt lastReceipt() {
		return lastReceipt;
	}

	public enum Service {
		ELECTRICITY("كهرباء"), WATER("مياه"), GAS("غاز"), INTERNET("إنترنت");

		private final String arabicName;

		Service(String arabicName) {
			this.arabicName = arabicName;
		}

		public String arabicName() {
			return arabicName;
		}
	}

	public record Quote(Service service, String accountNumber, BigDecimal amount) {
	}

	public record Receipt(Quote quote, BigDecimal remainingBalance, String reference) {
	}
}
