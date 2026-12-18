package com.paylink.ledger.infrastructure;

import static org.junit.jupiter.api.Assertions.assertEquals;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.condition.EnabledIfEnvironmentVariable;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.core.env.Environment;
import org.springframework.test.context.DynamicPropertyRegistry;
import org.springframework.test.context.DynamicPropertySource;

/** Starts the actual application against the migrated PostgreSQL schema with Hibernate validation on. */
@EnabledIfEnvironmentVariable(named = "PAYLINK_HARD_CASES_DB_URL", matches = ".+")
@SpringBootTest(properties = {"spring.flyway.enabled=true", "spring.jpa.hibernate.ddl-auto=validate",
		"spring.sql.init.mode=never", "paylink.execution.enabled=false", "paylink.notifications.poll-delay=PT24H"})
class PostgresSchemaValidationTests {
	@Autowired Environment environment;

	@DynamicPropertySource
	static void database(DynamicPropertyRegistry properties) {
		properties.add("spring.datasource.url", () -> System.getenv("PAYLINK_HARD_CASES_DB_URL"));
		properties.add("spring.datasource.username", () -> System.getenv("PAYLINK_HARD_CASES_DB_USER"));
		properties.add("spring.datasource.password", () -> System.getenv("PAYLINK_HARD_CASES_DB_PASSWORD"));
	}

	@Test
	void migratedSchemaPassesHibernateValidation() {
		assertEquals("validate", environment.getProperty("spring.jpa.hibernate.ddl-auto"));
	}
}
