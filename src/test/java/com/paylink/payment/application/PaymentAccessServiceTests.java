package com.paylink.payment.application;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

import java.util.Optional;
import java.util.UUID;

import org.junit.jupiter.api.Test;

class PaymentAccessServiceTests {
	@Test
	void customersAndAgentsCanOnlyReadTheirOwnPayments() {
		var repository = mock(PaymentAccessRepository.class);
		var customer = UUID.randomUUID();
		var agent = UUID.randomUUID();
		var payment = UUID.randomUUID();
		when(repository.findScope(payment)).thenReturn(Optional.of(new PaymentScope(customer, agent)));
		var service = new PaymentAccessService(repository);
		assertEquals(payment, service.requireAccess(payment, customer, "CUSTOMER"));
		assertEquals(payment, service.requireAccess(payment, agent, "AGENT"));
		assertEquals(payment, service.requireAccess(payment, UUID.randomUUID(), "SUPPORT"));
		assertThrows(PaymentNotFoundException.class,
				() -> service.requireAccess(payment, UUID.randomUUID(), "CUSTOMER"));
		assertThrows(PaymentNotFoundException.class,
				() -> service.requireAccess(payment, customer, "AGENT"));
	}
}
