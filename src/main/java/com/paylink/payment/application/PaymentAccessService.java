package com.paylink.payment.application;

import java.util.UUID;

import org.springframework.stereotype.Service;

@Service
public class PaymentAccessService {
	private final PaymentAccessRepository repository;

	public PaymentAccessService(PaymentAccessRepository repository) {
		this.repository = repository;
	}

	public UUID requireAccess(UUID paymentId, UUID actorId, String role) {
		PaymentScope scope = repository.findScope(paymentId).orElseThrow(PaymentNotFoundException::new);
		boolean allowed = switch (role) {
			case "CUSTOMER" -> actorId.equals(scope.customerId());
			case "AGENT" -> actorId.equals(scope.agentId());
			case "SUPPORT", "ADMIN" -> true;
			default -> false;
		};
		if (!allowed) {
			throw new PaymentNotFoundException();
		}
		return paymentId;
	}
}
