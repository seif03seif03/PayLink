package com.paylink.catalog.migration;

import static org.junit.jupiter.api.Assertions.assertTrue;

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
}
