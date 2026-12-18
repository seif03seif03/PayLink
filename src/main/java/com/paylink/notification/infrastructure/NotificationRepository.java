package com.paylink.notification.infrastructure;

import java.time.Instant;
import java.util.List;
import java.util.Optional;
import java.util.UUID;

import jakarta.persistence.LockModeType;

import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Lock;
import org.springframework.data.jpa.repository.Query;

public interface NotificationRepository extends JpaRepository<NotificationEntity, UUID> {
	List<NotificationEntity> findAllByEventIdOrderByChannel(UUID eventId);

	List<NotificationEntity> findAllByPaymentIdOrderByCreatedAtAscNotificationIdAsc(UUID paymentId);

	@Lock(LockModeType.PESSIMISTIC_WRITE)
	Optional<NotificationEntity> findLockedByNotificationId(UUID notificationId);

	@Query("select n.notificationId from NotificationEntity n where n.nextAttemptAt <= ?1 "
			+ "order by n.nextAttemptAt, n.notificationId")
	List<UUID> dueIds(Instant now, Pageable page);
}
