package com.paylink.ledger.infrastructure;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.nio.charset.StandardCharsets;
import java.sql.DriverManager;
import java.sql.SQLException;
import java.util.Arrays;
import java.util.UUID;
import java.util.stream.Collectors;

import org.flywaydb.core.Flyway;
import org.junit.jupiter.api.Test;
import org.springframework.core.io.ClassPathResource;
import org.springframework.jdbc.datasource.init.ScriptUtils;

class LedgerMigrationTests {
	@Test
	void ledgerMigrationFollowsTheCurrentSchemaSequence() {
		var flyway = Flyway.configure()
				.dataSource("jdbc:h2:mem:" + UUID.randomUUID(), "sa", "")
				.load();
		var scripts = Arrays.stream(flyway.info().pending())
				.collect(Collectors.toMap(migration -> migration.getVersion().toString(),
						migration -> migration.getScript()));

		assertEquals("V421__generic_notification_messages.sql", scripts.get("421"));
		assertEquals("V422__ledger_entries.sql", scripts.get("422"));
		assertEquals("V423__ledger_posting_operations.sql", scripts.get("423"));
		assertEquals("V424__ledger_entry_reversals.sql", scripts.get("424"));
		assertEquals("V425__wallets.sql", scripts.get("425"));
	}

	@Test
	void reversalMigrationRequiresOneLinkedExactSourceReference() throws Exception {
		try (var db = DriverManager.getConnection("jdbc:h2:mem:" + UUID.randomUUID()
				+ ";MODE=PostgreSQL"); var sql = db.createStatement()) {
			sql.execute("create table payment_record (payment_id UUID unique)");
			applyPortableDdl(db, "V422__ledger_entries.sql");
			applyPortableDdl(db, "V423__ledger_posting_operations.sql");
			UUID walletId = UUID.randomUUID();
			UUID sourceId = UUID.randomUUID();
			sql.execute("insert into ledger_posting_operation (operation_id, fingerprint, reason, created_at) "
					+ "values ('source-op', '" + "a".repeat(64) + "', 'source', current_timestamp)");
			sql.execute("insert into ledger_entry (ledger_entry_id, wallet_id, bucket, entry_type, "
					+ "signed_amount, currency, created_at, operation_id) values ('" + sourceId
					+ "', '" + walletId + "', 'AVAILABLE', 'TOP_UP', 12.00, 'EGP', current_timestamp, "
					+ "'source-op')");
			applyPortableDdl(db, "V424__ledger_entry_reversals.sql");
			sql.execute("insert into ledger_posting_operation (operation_id, fingerprint, reason, created_at) "
					+ "values ('reversal-op', '" + "b".repeat(64) + "', 'reversal', current_timestamp)");
			String reverseSql = "insert into ledger_entry (ledger_entry_id, wallet_id, bucket, entry_type, "
				+ "signed_amount, currency, created_at, operation_id, reversal_of_entry_id) values ('"
				+ UUID.randomUUID() + "', '" + walletId + "', 'AVAILABLE', 'REVERSAL', -12.00, 'EGP', "
				+ "current_timestamp, 'reversal-op', '" + sourceId + "')";
			sql.execute(reverseSql);
			sql.execute("insert into ledger_posting_operation (operation_id, fingerprint, reason, created_at) "
					+ "values ('reversal-op-2', '" + "c".repeat(64) + "', 'duplicate', current_timestamp)");
			assertThrows(SQLException.class, () -> sql.execute("insert into ledger_entry "
					+ "(ledger_entry_id, wallet_id, bucket, entry_type, signed_amount, currency, created_at, "
					+ "operation_id, reversal_of_entry_id) values ('" + UUID.randomUUID() + "', '"
					+ walletId + "', 'AVAILABLE', 'REVERSAL', -12.00, 'EGP', current_timestamp, "
					+ "'reversal-op-2', '" + sourceId + "')"));
		}
	}

	@Test
	void migrationEnforcesLedgerShapeAndRejectsZeroAndDuplicateMovements() throws Exception {
		try (var db = DriverManager.getConnection("jdbc:h2:mem:" + UUID.randomUUID()
				+ ";MODE=PostgreSQL"); var sql = db.createStatement()) {
			sql.execute("create table payment_record (payment_id UUID unique)");
			String migration = new String(new ClassPathResource(
					"db/migration/V422__ledger_entries.sql").getInputStream().readAllBytes(),
					StandardCharsets.UTF_8);
			String portableDdl = migration.substring(0, migration.indexOf("CREATE FUNCTION"));
			ScriptUtils.executeSqlScript(db, new org.springframework.core.io.ByteArrayResource(
					portableDdl.getBytes(StandardCharsets.UTF_8)));

			UUID walletId = UUID.randomUUID();
			UUID paymentId = UUID.randomUUID();
			sql.execute("insert into payment_record (payment_id) values ('" + paymentId + "')");
			sql.execute("insert into ledger_entry (ledger_entry_id, wallet_id, payment_id, bucket, entry_type, "
					+ "signed_amount, currency, created_at, operation_id) values ('"
					+ UUID.randomUUID() + "', '" + walletId + "', '" + paymentId
					+ "', 'AVAILABLE', 'TOP_UP', 10.00, 'EGP', current_timestamp, 'op-1')");
			assertThrows(SQLException.class, () -> sql.execute("insert into ledger_entry (ledger_entry_id, "
					+ "wallet_id, bucket, entry_type, signed_amount, currency, created_at, operation_id) "
					+ "values ('" + UUID.randomUUID() + "', '" + walletId
					+ "', 'AVAILABLE', 'TOP_UP', 0.00, 'EGP', current_timestamp, 'op-zero')"));
			assertThrows(SQLException.class, () -> sql.execute("insert into ledger_entry (ledger_entry_id, "
					+ "wallet_id, payment_id, bucket, entry_type, signed_amount, currency, created_at, "
					+ "operation_id) values ('" + UUID.randomUUID() + "', '" + walletId + "', '"
					+ paymentId + "', 'AVAILABLE', 'TOP_UP', 20.00, 'EGP', current_timestamp, 'op-1')"));
			assertTrue(migration.contains("BEFORE UPDATE OR DELETE ON ledger_entry"));
		}
	}

	@Test
	void postingOperationMigrationConnectsEntriesToImmutableOperationRecords() throws Exception {
		try (var db = DriverManager.getConnection("jdbc:h2:mem:" + UUID.randomUUID()
				+ ";MODE=PostgreSQL"); var sql = db.createStatement()) {
			sql.execute("create table payment_record (payment_id UUID unique)");
			applyPortableDdl(db, "V422__ledger_entries.sql");
			String migration = applyPortableDdl(db, "V423__ledger_posting_operations.sql");
			UUID operationPayment = UUID.randomUUID();
			UUID walletId = UUID.randomUUID();
			UUID entryId = UUID.randomUUID();
			sql.execute("insert into payment_record (payment_id) values ('" + operationPayment + "')");
			sql.execute("insert into ledger_posting_operation (operation_id, fingerprint, payment_id, "
					+ "reason, created_at) values ('posting-1', '"
					+ "a".repeat(64) + "', '" + operationPayment + "', 'test', current_timestamp)");
			sql.execute("insert into ledger_entry (ledger_entry_id, wallet_id, payment_id, bucket, "
					+ "entry_type, signed_amount, currency, created_at, operation_id) values ('"
					+ entryId + "', '" + walletId + "', '" + operationPayment
					+ "', 'AVAILABLE', 'TOP_UP', 10.00, 'EGP', current_timestamp, 'posting-1')");
			assertThrows(SQLException.class, () -> sql.execute("insert into ledger_entry "
					+ "(ledger_entry_id, wallet_id, bucket, entry_type, signed_amount, currency, "
					+ "created_at, operation_id) values ('" + UUID.randomUUID() + "', '"
					+ UUID.randomUUID() + "', 'AVAILABLE', 'TOP_UP', 5.00, 'EGP', current_timestamp, "
					+ "'missing-operation')"));
			assertTrue(migration.contains("BEFORE UPDATE OR DELETE ON ledger_posting_operation"));
		}
	}

	private String applyPortableDdl(java.sql.Connection db, String name) throws Exception {
		String migration = new String(new ClassPathResource("db/migration/" + name)
				.getInputStream().readAllBytes(), StandardCharsets.UTF_8);
		int triggerIndex = migration.indexOf("CREATE FUNCTION");
		String portableDdl = triggerIndex < 0 ? migration : migration.substring(0, triggerIndex);
		ScriptUtils.executeSqlScript(db, new org.springframework.core.io.ByteArrayResource(
				portableDdl.getBytes(StandardCharsets.UTF_8)));
		return migration;
	}
}
