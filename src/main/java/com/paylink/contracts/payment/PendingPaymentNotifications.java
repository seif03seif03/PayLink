package com.paylink.contracts.payment;

import java.time.Instant;
import java.util.List;
import java.util.UUID;

/** Payment retains the outcome until Notifications has durably queued its channels. */
public interface PendingPaymentNotifications {
	List<PaymentOutcomeEvent> claimDue(Instant now);

	void markQueued(UUID eventId);
}
