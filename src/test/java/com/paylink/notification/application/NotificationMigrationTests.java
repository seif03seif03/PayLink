package com.paylink.notification.application;

import static org.junit.jupiter.api.Assertions.assertEquals;

import java.sql.DriverManager;
import java.util.UUID;

import org.junit.jupiter.api.Test;
import org.springframework.core.io.ClassPathResource;
import org.springframework.jdbc.datasource.init.ScriptUtils;

class NotificationMigrationTests {
	@Test
	void oldRetryGetsDeadlineFromLastAttempt() throws Exception {
		try (var db = DriverManager.getConnection("jdbc:h2:mem:" + UUID.randomUUID() + ";MODE=PostgreSQL");
				var sql = db.createStatement()) {
			ScriptUtils.executeSqlScript(db, new ClassPathResource("db/migration/V411__notifications.sql"));
			sql.executeUpdate("""
					insert into notification values (random_uuid(), random_uuid(), random_uuid(),
					random_uuid(), 'SMS', 'PAYMENT_FAILED_SMS', 'failed', 'PENDING_RETRY', current_timestamp)
					""");
			sql.executeUpdate("""
					insert into notification_delivery_attempt
					select random_uuid(), notification_id, current_timestamp, false, 'offline' from notification
					""");
			ScriptUtils.executeSqlScript(db, new ClassPathResource("db/migration/V412__notification_schedule.sql"));
			try (var rows = sql.executeQuery("""
					select datediff(second, attempted_at, next_attempt_at)
					from notification join notification_delivery_attempt using(notification_id)
					""")) {
				rows.next();
				assertEquals(60, rows.getInt(1));
			}
		}
	}
}
