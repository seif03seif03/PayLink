package com.paylink.contracts.payment;

import com.paylink.biller.integration.resolution.PaymentEvidence;
import java.util.Optional;

public interface PaymentResolutionPort {

	Optional<PaymentEvidence> findByReference(String paymentReference);

	void resolve(PaymentResolution resolution);
}
