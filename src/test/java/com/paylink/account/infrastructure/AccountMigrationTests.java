package com.paylink.account.infrastructure;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;

import java.sql.DriverManager;
import java.sql.SQLException;
import java.util.Arrays;
import java.util.UUID;
import java.util.stream.Collectors;

import org.flywaydb.core.Flyway;
import org.junit.jupiter.api.Test;
import org.springframework.core.io.ClassPathResource;
import org.springframework.jdbc.datasource.init.ScriptUtils;

class AccountMigrationTests {

	@Test
	void accountMigrationFollowsTheCurrentDevelopSequence() {
		var flyway = Flyway.configure()
				.dataSource("jdbc:h2:mem:" + UUID.randomUUID(), "sa", "")
				.load();
		var scripts = Arrays.stream(flyway.info().pending())
				.collect(Collectors.toMap(migration -> migration.getVersion().toString(),
						migration -> migration.getScript()));

		assertEquals("V418__audit_record.sql", scripts.get("418"));
		assertEquals("V419__accounts.sql", scripts.get("419"));
		assertEquals("V420__account_verification_requests.sql", scripts.get("420"));
	}

	@Test
	void accountMigrationEnforcesTypeAndStaffRoleConstraints() throws Exception {
		try (var db = DriverManager.getConnection("jdbc:h2:mem:" + UUID.randomUUID()
				+ ";MODE=PostgreSQL"); var sql = db.createStatement()) {
			ScriptUtils.executeSqlScript(db,
					new ClassPathResource("db/migration/V419__accounts.sql"));
			sql.execute("insert into user_account (user_id, phone, display_name, password_hash, "
					+ "account_type, staff_role, verification_level, account_status, created_at) "
					+ "values (random_uuid(), '+201012345678', 'Customer', 'hash', 'CUSTOMER', "
					+ "null, 'BASIC', 'ACTIVE', current_timestamp)");

			assertThrows(SQLException.class, () -> sql.execute("insert into user_account "
					+ "(user_id, phone, display_name, password_hash, account_type, staff_role, "
					+ "verification_level, account_status, created_at) values (random_uuid(), "
					+ "'+201012345679', 'Invalid staff', 'hash', 'STAFF', null, 'BASIC', "
					+ "'ACTIVE', current_timestamp)"));
			var result = sql.executeQuery("select count(*) from user_account");
			result.next();
			assertEquals(1, result.getInt(1));
		}
	}

	@Test
	void verificationRequestMigrationEnforcesDecisionState() throws Exception {
		try (var db = DriverManager.getConnection("jdbc:h2:mem:" + UUID.randomUUID()
				+ ";MODE=PostgreSQL"); var sql = db.createStatement()) {
			ScriptUtils.executeSqlScript(db,
					new ClassPathResource("db/migration/V419__accounts.sql"));
			ScriptUtils.executeSqlScript(db,
					new ClassPathResource("db/migration/V420__account_verification_requests.sql"));
			sql.execute("insert into user_account (user_id, phone, display_name, password_hash, "
					+ "account_type, staff_role, verification_level, account_status, created_at) "
					+ "values ('00000000-0000-0000-0000-000000000001', '+201012345678', "
					+ "'Customer', 'hash', 'CUSTOMER', null, 'BASIC', 'ACTIVE', current_timestamp)");
			sql.execute("insert into account_verification_request (request_id, account_id, simulated_id, "
					+ "status, submitted_at) values ('00000000-0000-0000-0000-000000000002', "
					+ "'00000000-0000-0000-0000-000000000001', 'SIM-123', 'PENDING', current_timestamp)");

			assertThrows(SQLException.class, () -> sql.execute("insert into account_verification_request "
					+ "(request_id, account_id, simulated_id, status, submitted_at) values "
					+ "('00000000-0000-0000-0000-000000000003', "
					+ "'00000000-0000-0000-0000-000000000001', 'SIM-456', 'APPROVED', current_timestamp)"));
		}
	}
}
