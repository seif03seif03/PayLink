package com.paylink.notification.infrastructure;

import java.util.List;
import java.util.UUID;

import org.springframework.data.jpa.repository.JpaRepository;

public interface NotificationAttemptRepository extends JpaRepository<NotificationAttemptEntity, UUID> {
	List<NotificationAttemptEntity> findAllByNotificationIdOrderByAttemptedAt(UUID notificationId);
}
