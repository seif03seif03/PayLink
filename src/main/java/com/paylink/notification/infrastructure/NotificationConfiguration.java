package com.paylink.notification.infrastructure;

import java.util.Set;
import java.util.UUID;
import java.util.function.Predicate;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.scheduling.annotation.EnableScheduling;
import org.springframework.scheduling.concurrent.ThreadPoolTaskExecutor;

import com.paylink.contracts.notification.NotificationChannel;
import com.paylink.contracts.notification.NotificationDeliveryPort;

@EnableScheduling
@Configuration(proxyBeanMethods = false)
class NotificationConfiguration {
	private static final Logger LOG = LoggerFactory.getLogger(NotificationConfiguration.class);

	@Bean(defaultCandidate = false)
	ThreadPoolTaskExecutor notificationExecutor() {
		var worker = new ThreadPoolTaskExecutor();
		worker.setThreadNamePrefix("notification-");
		worker.setMaxPoolSize(1);
		worker.setWaitForTasksToCompleteOnShutdown(true);
		worker.setAwaitTerminationSeconds(10);
		return worker;
	}

	@Bean
	Predicate<UUID> hasPushToken(@Value("${paylink.notifications.mock.without-push:}") Set<UUID> missing) {
		return account -> !missing.contains(account);
	}

	@Bean
	NotificationDeliveryPort smsDeliveryAdapter(
			@Value("${paylink.notifications.mock.sms-available:true}") boolean available) {
		return mockProvider(NotificationChannel.SMS, available);
	}

	@Bean
	NotificationDeliveryPort pushDeliveryAdapter(
			@Value("${paylink.notifications.mock.push-available:true}") boolean available) {
		return mockProvider(NotificationChannel.PUSH, available);
	}

	private NotificationDeliveryPort mockProvider(NotificationChannel channel, boolean available) {
		return request -> {
			if (channel != request.channel()) {
				throw new IllegalArgumentException("Incorrect notification channel");
			}
			if (!available) {
				throw new IllegalStateException("Mock provider unavailable");
			}
			LOG.info("Mock {} accepted notification {}", channel, request.notificationId());
		};
	}
}
