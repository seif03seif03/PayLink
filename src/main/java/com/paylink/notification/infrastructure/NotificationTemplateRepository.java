package com.paylink.notification.infrastructure;

import java.util.Optional;

import org.springframework.data.jpa.repository.JpaRepository;

import com.paylink.contracts.notification.NotificationChannel;
import com.paylink.contracts.payment.PaymentStatus;

public interface NotificationTemplateRepository
		extends JpaRepository<NotificationTemplateEntity, java.util.UUID> {
	Optional<NotificationTemplateEntity> findByChannelAndPaymentStatusAndActiveTrue(
			NotificationChannel channel, PaymentStatus paymentStatus);
}
