package com.paylink.biller.reconciliation;

import java.util.List;
import java.util.Locale;

import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

/** Exposes the event-fed settlement worklist to administrators. */
@RestController
@RequestMapping("/api/admin/reconciliation/events")
@ConditionalOnProperty(name = "paylink.event-bus.enabled", havingValue = "true")
public class ReconciliationEventsController {
	private final ReconciliationEventInbox inbox;

	public ReconciliationEventsController(ReconciliationEventInbox inbox) {
		this.inbox = inbox;
	}

	@GetMapping("/{billerCode}")
	public List<ReconciliationEventInbox.PendingSettlement> pending(@PathVariable String billerCode) {
		return inbox.pending(billerCode.trim().toUpperCase(Locale.ROOT));
	}
}
