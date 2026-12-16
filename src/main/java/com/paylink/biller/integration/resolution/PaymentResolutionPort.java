package com.paylink.biller.integration.resolution;

import java.time.LocalDate;
import java.util.List;
import java.util.Optional;

public interface PaymentResolutionPort {

	Optional<PaymentEvidence> findByReference(String paymentReference);

	List<PaymentEvidence> findUnknownByBillerAndDate(String billerCode, LocalDate businessDate);

	void resolve(PaymentResolution resolution);
}
