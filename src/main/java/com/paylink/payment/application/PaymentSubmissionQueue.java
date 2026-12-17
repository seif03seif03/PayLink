package com.paylink.payment.application;

import java.util.Map;

import com.paylink.contracts.payment.QuoteSnapshot;

public interface PaymentSubmissionQueue {
	void enqueue(PaymentInitiationResult held, QuoteSnapshot quote, Map<String, String> inputs);
}
