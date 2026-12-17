package com.paylink.contracts.biller;

import java.util.Map;
import java.util.UUID;
import com.paylink.contracts.common.Money;

public record PaymentSubmission(UUID paymentId, String paymentReference, UUID serviceId,
		Map<String, String> customerInputs, Money billAmount) {
}
