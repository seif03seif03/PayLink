package com.paylink.biller.reconciliation;

import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.doThrow;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import java.time.Clock;
import java.time.LocalDate;
import java.util.UUID;

import com.paylink.contracts.audit.AuditPort;
import org.junit.jupiter.api.Test;
import org.springframework.security.core.Authentication;

class ReconciliationControllerAuditTests {
	@Test
	void auditFailurePreventsReconciliation() {
		var service = mock(ReconciliationService.class);
		var audit = mock(AuditPort.class);
		var auth = mock(Authentication.class);
		when(auth.getName()).thenReturn(UUID.randomUUID().toString());
		doThrow(new IllegalStateException("audit unavailable")).when(audit).record(any());
		var controller = new ReconciliationController(service, audit, Clock.systemUTC());
		assertThrows(IllegalStateException.class,
				() -> controller.reconcile("ELECTROCO", LocalDate.of(2026, 12, 17), "file.csv", "content", auth));
		verify(service, never()).reconcile(any(), any(), any(), any());
	}
}
