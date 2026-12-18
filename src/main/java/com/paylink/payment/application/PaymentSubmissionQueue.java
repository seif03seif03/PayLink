package com.paylink.payment.application;

import java.util.Map;
import java.util.UUID;

import com.paylink.contracts.payment.QuoteSnapshot;

public interface PaymentSubmissionQueue {
	void prepare(UUID paymentId, QuoteSnapshot quote);
	void discard(UUID paymentId);
	void enqueue(PaymentInitiationResult held, QuoteSnapshot quote, Map<String, String> inputs);
}
