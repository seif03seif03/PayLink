package com.paylink.notification.application;

import java.time.Clock;
import java.time.Instant;
import java.util.EnumSet;
import java.util.Map;
import java.util.UUID;
import java.util.concurrent.Executor;
import java.util.function.Predicate;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Qualifier;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;
import org.springframework.transaction.event.TransactionPhase;
import org.springframework.transaction.event.TransactionalEventListener;

import com.paylink.contracts.notification.NotificationChannel;
import com.paylink.contracts.notification.NotificationDeliveryPort;
import com.paylink.contracts.notification.NotificationRequest;
import com.paylink.contracts.notification.NotificationRequestedEvent;
import com.paylink.contracts.payment.PaymentOutcomeEvent;
import com.paylink.contracts.payment.PaymentStatus;
import com.paylink.contracts.payment.PendingPaymentNotifications;

@Component
public class NotificationListener {
	private static final Logger LOG = LoggerFactory.getLogger(NotificationListener.class);
	private final NotificationStore store;
	private final PendingPaymentNotifications pending;
	private final Clock clock;
	private final Executor executor;
	private final Predicate<UUID> hasPushToken;
	private final Map<NotificationChannel, NotificationDeliveryPort> providers;
	@Value("${paylink.event-bus.enabled:false}")
	private boolean eventBusEnabled;

	public NotificationListener(NotificationStore store, Clock clock, PendingPaymentNotifications pending,
			@Qualifier("notificationExecutor") Executor executor,
			@Qualifier("hasPushToken") Predicate<UUID> hasPushToken,
			@Qualifier("smsDeliveryAdapter") NotificationDeliveryPort sms,
			@Qualifier("pushDeliveryAdapter") NotificationDeliveryPort push) {
		this.store = store;
		this.pending = pending;
		this.clock = clock;
		this.executor = executor;
		this.hasPushToken = hasPushToken;
		this.providers = Map.of(NotificationChannel.SMS, sms, NotificationChannel.PUSH, push);
	}

	// Publishers outside a transaction must supply an already committed outcome.
	@TransactionalEventListener(phase = TransactionPhase.AFTER_COMMIT, fallbackExecution = true)
	public void onOutcome(PaymentOutcomeEvent event) {
		if (!eventBusEnabled && (event.status() == PaymentStatus.COMPLETED || event.status() == PaymentStatus.FAILED)) {
			executor.execute(() -> dispatch(event));
		}
	}

	/** Called by the durable event bus after the payment transaction commits. */
	public void consumeOutcome(PaymentOutcomeEvent event) {
		dispatch(event);
	}

	@TransactionalEventListener(phase = TransactionPhase.AFTER_COMMIT, fallbackExecution = true)
	public void onNotificationRequested(NotificationRequestedEvent event) {
		executor.execute(() -> {
			var channels = EnumSet.of(NotificationChannel.SMS);
			if (hasPushToken.test(event.recipientAccountId())) {
				channels.add(NotificationChannel.PUSH);
			}
			store.createForMessage(event, channels)
					.forEach(row -> attempt(row.notificationId(), clock.instant()));
		});
	}

	private void dispatch(PaymentOutcomeEvent event) {
		var channels = EnumSet.of(NotificationChannel.SMS);
		if (hasPushToken.test(event.accountId())) {
			channels.add(NotificationChannel.PUSH);
		}
		var queued = store.createForOutcome(event, channels);
		// A crash between creation and acknowledgement is safe because creation is idempotent.
		pending.markQueued(event.eventId());
		queued.forEach(row -> attempt(row.notificationId(), clock.instant()));
	}

	@Scheduled(fixedDelayString = "${paylink.notifications.poll-delay:PT5S}")
	public void poll() {
		deliverDue(clock.instant());
		if (!eventBusEnabled) {
			pending.claimDue(clock.instant()).forEach(this::onOutcome);
		}
	}

	void deliverDue(Instant now) {
		store.dueIds(now).forEach(id -> attempt(id, now));
	}

	private void attempt(UUID id, Instant now) {
		try {
			store.tryDeliver(id, now, this::deliver);
		} catch (RuntimeException ex) {
			LOG.error("Could not process notification {}", id, ex);
		}
	}

	private void deliver(StoredNotification row) {
		var request = new NotificationRequest(row.notificationId(), row.recipientAccountId(),
				row.channel(), row.templateCode(), row.message());
		providers.get(row.channel()).deliver(request);
	}
}
