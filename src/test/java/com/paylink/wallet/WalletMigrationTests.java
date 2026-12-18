package com.paylink.wallet;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.sql.DriverManager;
import java.sql.SQLException;
import java.util.Arrays;
import java.util.UUID;
import java.util.stream.Collectors;

import org.flywaydb.core.Flyway;
import org.junit.jupiter.api.Test;
import org.springframework.core.io.ClassPathResource;
import org.springframework.jdbc.datasource.init.ScriptUtils;

class WalletMigrationTests {
	@Test
	void walletMigrationFollowsLedgerMigrations() {
		var flyway = Flyway.configure()
				.dataSource("jdbc:h2:mem:" + UUID.randomUUID(), "sa", "")
				.load();
		var scripts = Arrays.stream(flyway.info().pending())
				.collect(Collectors.toMap(migration -> migration.getVersion().toString(),
						migration -> migration.getScript()));

		assertEquals("V424__ledger_entry_reversals.sql", scripts.get("424"));
		assertEquals("V425__wallets.sql", scripts.get("425"));
		assertEquals("V426__wallet_top_up_operation.sql", scripts.get("426"));
	}

	@Test
	void enforcesOneAccountWalletAndLedgerWalletReferencesWithoutBalanceColumns() throws Exception {
		try (var db = DriverManager.getConnection("jdbc:h2:mem:" + UUID.randomUUID()
				+ ";MODE=PostgreSQL"); var sql = db.createStatement()) {
			sql.execute("create table user_account (user_id UUID primary key)");
			sql.execute("create table ledger_entry (wallet_id UUID)");
			ScriptUtils.executeSqlScript(db, new ClassPathResource("db/migration/V425__wallets.sql"));
			UUID accountId = UUID.randomUUID();
			UUID walletId = UUID.randomUUID();
			sql.execute("insert into user_account (user_id) values ('" + accountId + "')");
			sql.execute("insert into wallet (wallet_id, owner_user_id, wallet_type, currency, created_at) "
					+ "values ('" + walletId + "', '" + accountId
					+ "', 'CUSTOMER', 'EGP', current_timestamp)");
			assertThrows(SQLException.class, () -> sql.execute("insert into wallet (wallet_id, owner_user_id, "
					+ "wallet_type, currency, created_at) values ('" + UUID.randomUUID() + "', '"
					+ accountId + "', 'CUSTOMER', 'EGP', current_timestamp)"));
			assertThrows(SQLException.class, () -> sql.execute("insert into ledger_entry (wallet_id) values ('"
					+ UUID.randomUUID() + "')"));
			try (var columns = db.getMetaData().getColumns(null, null, "WALLET", null)) {
				var names = new java.util.ArrayList<String>();
				while (columns.next()) {
					names.add(columns.getString("COLUMN_NAME").toLowerCase());
				}
				assertTrue(names.contains("owner_user_id"));
				assertTrue(names.contains("currency"));
				assertTrue(names.stream().noneMatch(name -> name.contains("balance")));
			}
		}
	}
}
