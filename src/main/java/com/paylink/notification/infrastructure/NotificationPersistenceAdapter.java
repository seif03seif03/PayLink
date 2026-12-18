package com.paylink.notification.infrastructure;

import java.time.Duration;
import java.time.Instant;
import java.util.EnumSet;
import java.util.List;
import java.util.Set;
import java.util.UUID;
import java.util.function.Consumer;

import org.springframework.beans.factory.annotation.Value;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.data.domain.PageRequest;
import org.springframework.stereotype.Service;
import org.springframework.transaction.PlatformTransactionManager;
import org.springframework.transaction.TransactionDefinition;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.transaction.support.TransactionTemplate;

import com.paylink.contracts.notification.NotificationChannel;
import com.paylink.contracts.notification.NotificationRequestedEvent;
import com.paylink.contracts.payment.PaymentOutcomeEvent;
import com.paylink.contracts.payment.PaymentStatus;
import com.paylink.notification.application.NotificationAttempt;
import com.paylink.notification.application.NotificationStore;
import com.paylink.notification.application.StoredNotification;

/** Persists independent SMS/push work items and their immutable delivery-attempt history. */
@Service
public class NotificationPersistenceAdapter implements NotificationStore {
	private static final String DEFAULT_COMPLETED = "Payment {{reference}} to {{biller}} completed. Bill EGP {{amount}}. Total EGP {{total}}.";
	private static final String DEFAULT_FAILED = "Payment {{reference}} failed: {{reason}}.";

	private final NotificationRepository notificationRepository;
	private final NotificationAttemptRepository attemptRepository;
	private final NotificationTemplateRepository templateRepository;
	private final TransactionTemplate creation;
	private final Duration retryDelay;

	public NotificationPersistenceAdapter(NotificationRepository notificationRepository,
			NotificationAttemptRepository attemptRepository,
			NotificationTemplateRepository templateRepository, PlatformTransactionManager manager,
			@Value("${paylink.notifications.retry-delay:PT1M}") Duration retryDelay) {
		if (retryDelay.isNegative() || retryDelay.isZero()) {
			throw new IllegalArgumentException("Retry delay must be positive");
		}
		this.retryDelay = retryDelay;
		creation = new TransactionTemplate(manager);
		creation.setPropagationBehavior(TransactionDefinition.PROPAGATION_REQUIRES_NEW);
		this.notificationRepository = notificationRepository;
		this.attemptRepository = attemptRepository;
		this.templateRepository = templateRepository;
	}

	@Override
	public List<StoredNotification> createForOutcome(PaymentOutcomeEvent event, Set<NotificationChannel> channels) {
		requireTerminal(event.status());
		try {
			return creation.execute(tx -> insert(event, EnumSet.copyOf(channels)));
		} catch (DataIntegrityViolationException conflict) {
			// The unique event/channel constraint resolves simultaneous inserts. Check after rollback.
			if (!notificationRepository.findAllByEventIdOrderByChannel(event.eventId()).isEmpty()) {
				return List.of();
			}
			throw conflict;
		}
	}

	@Override
	public List<StoredNotification> createForMessage(NotificationRequestedEvent event,
			Set<NotificationChannel> channels) {
		if (event == null || event.eventId() == null || event.recipientAccountId() == null
				|| event.templateCode() == null || event.templateCode().isBlank()
				|| event.message() == null || event.message().isBlank() || event.occurredAt() == null) {
			throw new IllegalArgumentException("notification event fields must be present");
		}
		if (event.templateCode().length() > 100
				|| event.message().length() > NotificationEntity.MAX_MESSAGE_LENGTH) {
			throw new IllegalArgumentException("notification event fields exceed storage limits");
		}
		if (channels == null || channels.isEmpty()) {
			throw new IllegalArgumentException("at least one notification channel is required");
		}
		try {
			return creation.execute(tx -> insertMessage(event, EnumSet.copyOf(channels)));
		} catch (DataIntegrityViolationException conflict) {
			if (!notificationRepository.findAllByEventIdOrderByChannel(event.eventId()).isEmpty()) {
				return List.of();
			}
			throw conflict;
		}
	}

	private List<StoredNotification> insertMessage(NotificationRequestedEvent event,
			Set<NotificationChannel> channels) {
		if (!notificationRepository.findAllByEventIdOrderByChannel(event.eventId()).isEmpty()) {
			return List.of();
		}
		for (NotificationChannel channel : channels) {
			notificationRepository.save(new NotificationEntity(event.eventId(), null,
					event.recipientAccountId(), channel, event.templateCode(), event.message(),
					event.occurredAt()));
		}
		return findByEventId(event.eventId());
	}

	private List<StoredNotification> insert(PaymentOutcomeEvent event, Set<NotificationChannel> channels) {
		if (!notificationRepository.findAllByEventIdOrderByChannel(event.eventId()).isEmpty()) {
			return List.of();
		}
		for (NotificationChannel channel : channels) {
			Template template = templateFor(channel, event.status());
			notificationRepository.save(new NotificationEntity(event.eventId(), event.paymentId(),
					event.accountId(), channel, template.code(), render(template.body(), event),
					event.occurredAt()));
		}
		return findByEventId(event.eventId());
	}

	@Override
	@Transactional(readOnly = true)
	public List<StoredNotification> findByEventId(UUID eventId) {
		return notificationRepository.findAllByEventIdOrderByChannel(eventId).stream()
				.map(this::toStoredNotification).toList();
	}

	@Override
	@Transactional(readOnly = true)
	public List<StoredNotification> findByPaymentId(UUID paymentId) {
		return notificationRepository.findAllByPaymentIdOrderByCreatedAtAscNotificationIdAsc(paymentId).stream()
				.map(this::toStoredNotification).toList();
	}

	@Override
	@Transactional
	public StoredNotification recordAttempt(UUID notificationId, Instant attemptedAt, boolean delivered,
			String failureReason) {
		var notification = locked(notificationId);
		if (!notification.due(attemptedAt)) {
			throw new IllegalStateException("Notification is not due");
		}
		return record(notification, attemptedAt, delivered, failureReason);
	}

	@Override
	public List<UUID> dueIds(Instant now) {
		return notificationRepository.dueIds(now, PageRequest.of(0, 100));
	}

	@Override
	@Transactional
	public void tryDeliver(UUID id, Instant now, Consumer<StoredNotification> send) {
		var notification = locked(id);
		if (!notification.due(now)) {
			return;
		}
		var row = toStoredNotification(notification);
		String failure = null;
		try {
			send.accept(row);
		} catch (RuntimeException ex) {
			failure = row.channel() + " delivery failed (" + ex.getClass().getSimpleName() + ")";
		}
		record(notification, now, failure == null, failure);
	}

	private NotificationEntity locked(UUID id) {
		return notificationRepository.findLockedByNotificationId(id)
				.orElseThrow(() -> new IllegalArgumentException("Notification was not found"));
	}

	private StoredNotification record(NotificationEntity notification, Instant attemptedAt,
			boolean delivered, String failureReason) {
		if (!delivered && (failureReason == null || failureReason.isBlank())) {
			throw new IllegalArgumentException("A failed delivery needs a reason");
		}
		attemptRepository.save(new NotificationAttemptEntity(notification.notificationId(), attemptedAt, delivered,
				delivered ? null : failureReason));
		int count = attemptRepository.findAllByNotificationIdOrderByAttemptedAt(notification.notificationId()).size();
		notification.finishAttempt(delivered, count, attemptedAt.plus(retryDelay));
		return toStoredNotification(notification);
	}

	private Template templateFor(NotificationChannel channel, PaymentStatus status) {
		return templateRepository.findByChannelAndPaymentStatusAndActiveTrue(channel, status)
				.map(template -> new Template(template.templateCode(), template.bodyTemplate()))
				.orElseGet(() -> new Template(defaultCode(channel, status), defaultBody(status)));
	}

	private String render(String body, PaymentOutcomeEvent event) {
		String message = body.replace("{{reference}}", event.paymentReference())
				.replace("{{biller}}", event.billerCode() == null || event.billerCode().isBlank() ? "biller" : event.billerCode())
				.replace("{{amount}}", event.billAmount().amount().toPlainString())
				.replace("{{fee}}", event.feeAmount().amount().toPlainString())
				.replace("{{total}}", event.totalAmount().amount().toPlainString())
				.replace("{{reason}}", event.reason() == null ? "no reason provided" : event.reason());
		if (message.length() <= NotificationEntity.MAX_MESSAGE_LENGTH) {
			return message;
		}
		int end = NotificationEntity.MAX_MESSAGE_LENGTH - 1;
		if (Character.isHighSurrogate(message.charAt(end - 1))) {
			end--;
		}
		return message.substring(0, end) + "…";
	}

	private String defaultCode(NotificationChannel channel, PaymentStatus status) {
		return "PAYMENT_" + status.name() + "_" + channel.name();
	}

	private String defaultBody(PaymentStatus status) {
		return status == PaymentStatus.COMPLETED ? DEFAULT_COMPLETED : DEFAULT_FAILED;
	}

	private void requireTerminal(PaymentStatus status) {
		if (status != PaymentStatus.COMPLETED && status != PaymentStatus.FAILED) {
			throw new IllegalArgumentException("Notifications require a completed or failed payment");
		}
	}

	private StoredNotification toStoredNotification(NotificationEntity notification) {
		List<NotificationAttempt> attempts = attemptRepository
				.findAllByNotificationIdOrderByAttemptedAt(notification.notificationId()).stream()
				.map(attempt -> new NotificationAttempt(attempt.attemptId(), attempt.attemptedAt(),
						attempt.delivered(), attempt.failureReason()))
				.toList();
		return new StoredNotification(notification.notificationId(), notification.eventId(),
				notification.recipientAccountId(), notification.channel(), notification.templateCode(),
				notification.renderedMessage(), notification.deliveryStatus(), notification.createdAt(),
				attempts);
	}

	private record Template(String code, String body) {
	}
}
