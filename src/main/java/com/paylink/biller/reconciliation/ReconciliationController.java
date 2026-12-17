package com.paylink.biller.reconciliation;

import java.time.LocalDate;
import java.util.UUID;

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

	public ReconciliationController(ReconciliationService reconciliationService) {
		this.reconciliationService = reconciliationService;
	}

	@PostMapping(
			path = "/{billerCode}/{businessDate}",
			consumes = {MediaType.TEXT_PLAIN_VALUE, "text/csv"})
	public ReconciliationReport reconcile(
			@PathVariable String billerCode,
			@PathVariable LocalDate businessDate,
			@RequestHeader("X-Settlement-File-Name") String fileName,
			@RequestBody String fileContent) {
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
