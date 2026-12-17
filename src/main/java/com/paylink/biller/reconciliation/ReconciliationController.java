package com.paylink.biller.reconciliation;

import java.time.LocalDate;
import java.time.Clock;
import java.util.UUID;

import com.paylink.contracts.audit.AuditPort;
import com.paylink.contracts.audit.AuditRecordCommand;
import org.springframework.security.core.Authentication;
import org.springframework.http.MediaType;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestHeader;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/api/admin/reconciliation")
public class ReconciliationController {

	private final ReconciliationService reconciliationService;
	private final AuditPort audit;
	private final Clock clock;

	public ReconciliationController(ReconciliationService reconciliationService, AuditPort audit, Clock clock) {
		this.reconciliationService = reconciliationService;
		this.audit = audit;
		this.clock = clock;
	}

	@PostMapping(
			path = "/{billerCode}/{businessDate}",
			consumes = {MediaType.TEXT_PLAIN_VALUE, "text/csv"})
	public ReconciliationReport reconcile(
			@PathVariable String billerCode,
			@PathVariable LocalDate businessDate,
			@RequestHeader("X-Settlement-File-Name") String fileName,
			@RequestBody String fileContent,
			Authentication authentication) {
		String subject = authentication.getName();
		UUID actor;
		try {
			actor = UUID.fromString(subject);
		} catch (IllegalArgumentException nonUuidSubject) {
			actor = null;
		}
		// Record the request before processing; the service may resolve payments in separate transactions.
		audit.record(new AuditRecordCommand(actor, null, "RECONCILIATION_REQUESTED",
				"Reconciliation requested by " + subject + " for " + billerCode + " on " + businessDate,
				clock.instant(), "reconciliation-request:" + UUID.randomUUID()));
		return reconciliationService.reconcile(
				billerCode,
				businessDate,
				fileName,
				fileContent);
	}

	@GetMapping("/{batchId}")
	public ReconciliationReport getReport(@PathVariable UUID batchId) {
		return reconciliationService.getReport(batchId);
	}
}
