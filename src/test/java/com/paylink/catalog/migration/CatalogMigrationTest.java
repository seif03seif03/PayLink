package com.paylink.catalog.migration;

import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.junit.jupiter.api.Assertions.assertFalse;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;

import org.junit.jupiter.api.Test;

class CatalogMigrationTest {

	private static final Path MIGRATION =
			Path.of("src/main/resources/db/migration/V401__catalog_tables.sql");

	@Test
	void catalogMigrationDefinesTablesAndConstraints() throws IOException {
		assertTrue(Files.exists(MIGRATION), "Catalog migration must exist");

		String sql = Files.readString(MIGRATION, StandardCharsets.UTF_8).toUpperCase();

		assertTrue(sql.contains("CREATE TABLE BILLER"));
		assertTrue(sql.contains("CREATE TABLE BILLER_SERVICE"));
		assertTrue(sql.contains("CREATE TABLE SERVICE_INPUT_FIELD"));
		assertTrue(sql.contains("UNIQUE (CODE)"));
		assertTrue(sql.contains("UNIQUE (BILLER_ID, SERVICE_CODE)"));
		assertTrue(sql.contains("NUMERIC(12,2)"));
		assertTrue(sql.contains("REFERENCES BILLER"));
		assertTrue(sql.contains("REFERENCES BILLER_SERVICE"));
	}

	@Test
	void followUpMigrationsDefineCatalogAuditCallbacksAndReconciliation() throws IOException {
		String auditSql = Files.readString(
				Path.of("src/main/resources/db/migration/V402__catalog_audit.sql"),
				StandardCharsets.UTF_8).toUpperCase();
		String integrationSql = Files.readString(
				Path.of("src/main/resources/db/migration/V403__biller_callbacks_and_reconciliation.sql"),
				StandardCharsets.UTF_8).toUpperCase();
		String jobSql = Files.readString(
				Path.of("src/main/resources/db/migration/V404__biller_job_queue.sql"),
				StandardCharsets.UTF_8).toUpperCase();

		assertTrue(auditSql.contains("CREATE TABLE CATALOG_AUDIT_RECORD"));
		assertTrue(auditSql.contains("UNIQUE (OPERATION_ID)"));
		assertTrue(integrationSql.contains("CREATE TABLE CALLBACK_EVENT"));
		assertTrue(integrationSql.contains("CREATE TABLE RECONCILIATION_BATCH"));
		assertTrue(integrationSql.contains("CREATE TABLE RECONCILIATION_LINE"));
		assertTrue(integrationSql.contains("UNIQUE (BILLER_CODE, BUSINESS_DATE, FILE_HASH)"));
		assertTrue(jobSql.contains("CREATE TABLE BILLER_JOB"));
		assertTrue(jobSql.contains("UNIQUE (PAYMENT_REFERENCE, JOB_TYPE, ATTEMPT_NUMBER)"));
	}

	@Test
	void paymentMigrationUsesAUniqueVersionAndContainsWalletAndQuoteInvariants() throws IOException {
		Path migrationDirectory = Path.of("src/main/resources/db/migration");
		Path paymentMigration = migrationDirectory.resolve("V416__payment_processing.sql");
		assertTrue(Files.exists(paymentMigration));
		assertFalse(Files.exists(migrationDirectory.resolve("V407__payment_processing.sql")));
		assertFalse(Files.exists(migrationDirectory.resolve("V406__payment_processing.sql")));

		String sql = Files.readString(paymentMigration, StandardCharsets.UTF_8).toUpperCase();
		assertTrue(sql.contains("CONSUMED_AT TIMESTAMP WITH TIME ZONE"));
		assertTrue(sql.contains("AGENT_ACCOUNT_ID UUID"));
		assertTrue(sql.contains("CREATE TABLE PAYMENT_WALLET_OPERATION"));
		assertTrue(sql.contains("CREATE TABLE PAYMENT_FINANCIAL_ENTRY"));
		assertTrue(sql.contains("CREATE TABLE PAYMENT_RECORD_ATTEMPT"));
		assertTrue(sql.contains("CREATE TABLE PAYMENT_RECORD_IDEMPOTENCY"));
	}
}
