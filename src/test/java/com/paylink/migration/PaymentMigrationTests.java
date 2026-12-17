package com.paylink.migration;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.sql.DriverManager;
import java.util.Arrays;
import java.util.UUID;
import java.util.stream.Collectors;

import org.flywaydb.core.Flyway;
import org.junit.jupiter.api.Test;
import org.springframework.core.io.ClassPathResource;
import org.springframework.jdbc.datasource.init.ScriptUtils;

class PaymentMigrationTests {
	@Test
	void flywayResolvesOneMigrationPerVersionIncludingCatalogPrerequisites() {
		var flyway = Flyway.configure()
				.dataSource("jdbc:h2:mem:" + UUID.randomUUID(), "sa", "")
				.load();
		var scripts = Arrays.stream(flyway.info().pending())
				.collect(Collectors.toMap(migration -> migration.getVersion().toString(),
						migration -> migration.getScript()));
		for (int version = 401; version <= 418; version++) {
			assertTrue(scripts.containsKey(Integer.toString(version)), "Missing V" + version);
		}
		assertEquals("V407__payment_attempts.sql", scripts.get("407"));
		assertEquals("V410__payment_idempotency.sql", scripts.get("410"));
		assertEquals("V416__payment_processing.sql", scripts.get("416"));
		assertEquals("V417__quote_provider_reference.sql", scripts.get("417"));
		assertEquals("V418__audit_record.sql", scripts.get("418"));
	}

	@Test
	void ownerBasedPaymentRecordsDoNotReplaceAccountBasedAttemptsOrIdempotency() throws Exception {
		try (var db = DriverManager.getConnection("jdbc:h2:mem:" + UUID.randomUUID() + ";MODE=PostgreSQL");
				var sql = db.createStatement()) {
			for (var script : new String[] {"V407__payment_attempts.sql", "V408__fraud_account_velocity_lock.sql",
					"V410__payment_idempotency.sql", "V416__payment_processing.sql"}) {
				ScriptUtils.executeSqlScript(db, new ClassPathResource("db/migration/" + script));
			}
			// Compile the two different query shapes used by the payment implementations.
			sql.execute("select account_id, payment_attempt_id from payment_attempt");
			sql.execute("select account_id, payment_id, payment_status from payment_idempotency");
			sql.execute("select owner_id, idempotency_key, attempted_at from payment_record_attempt");
			sql.execute("select owner_id, idempotency_key, payment_reference from payment_record_idempotency");
		}
	}
}
