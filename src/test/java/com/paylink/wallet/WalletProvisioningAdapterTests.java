package com.paylink.wallet;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertThrows;

import java.time.Clock;
import java.util.List;
import java.util.UUID;

import com.paylink.contracts.account.AccountPort;
import com.paylink.contracts.account.AccountSnapshot;
import com.paylink.contracts.account.AccountStatus;
import com.paylink.contracts.account.AccountType;
import com.paylink.contracts.account.VerificationLevel;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.jdbc.datasource.DataSourceTransactionManager;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.jdbc.datasource.DriverManagerDataSource;
import org.springframework.transaction.support.TransactionTemplate;

class WalletProvisioningAdapterTests {
	private final DriverManagerDataSource dataSource = new DriverManagerDataSource(
			"jdbc:h2:mem:wallet-provisioning;MODE=PostgreSQL;DB_CLOSE_DELAY=-1", "sa", "");
	private final JdbcTemplate jdbc = new JdbcTemplate(dataSource);
	private WalletProvisioningAdapter provisioning;

	@BeforeEach
	void setUp() {
		jdbc.execute("DROP ALL OBJECTS");
		jdbc.execute("CREATE TABLE user_account (user_id UUID PRIMARY KEY, account_type VARCHAR(20) NOT NULL, "
				+ "account_status VARCHAR(20) NOT NULL)");
		jdbc.execute("CREATE TABLE wallet (wallet_id UUID PRIMARY KEY, owner_user_id UUID UNIQUE, "
				+ "wallet_type VARCHAR(20) NOT NULL, currency CHAR(3) NOT NULL, wallet_code VARCHAR(40), "
				+ "created_at TIMESTAMP WITH TIME ZONE NOT NULL, "
				+ "FOREIGN KEY (owner_user_id) REFERENCES user_account(user_id))");
		jdbc.execute("CREATE TABLE payment_wallet (owner_id VARCHAR(255) PRIMARY KEY)");
		provisioning = new WalletProvisioningAdapter(jdbc, Clock.systemUTC(), accountPort());
	}

	@Test
	void opensCustomerAndAgentWalletsWithOneToOneAccountAssociation() {
		UUID customerId = addAccount("CUSTOMER", "ACTIVE");
		UUID agentId = addAccount("AGENT", "ACTIVE");

		provisioning.openWallet(customerId);
		provisioning.openWallet(agentId);

		assertEquals("CUSTOMER", walletType(customerId));
		assertEquals("AGENT", walletType(agentId));
		assertEquals(2, jdbc.queryForObject("SELECT COUNT(*) FROM wallet", Integer.class));
		assertEquals(2, jdbc.queryForObject("SELECT COUNT(*) FROM payment_wallet", Integer.class));
	}

	@Test
	void repeatedOpenKeepsTheSameWalletAndCreationTime() {
		UUID accountId = addAccount("CUSTOMER", "ACTIVE");

		provisioning.openWallet(accountId);
		WalletData first = wallet(accountId);
		provisioning.openWallet(accountId);
		WalletData second = wallet(accountId);

		assertEquals(first, second);
	}

	@Test
	void rejectsMissingStaffAndClosedAccountWalletOwners() {
		UUID missing = UUID.randomUUID();
		UUID staff = addAccount("STAFF", "ACTIVE");
		UUID closed = addAccount("CUSTOMER", "CLOSED");

		assertThrows(RuntimeException.class, () -> provisioning.openWallet(missing));
		assertThrows(IllegalArgumentException.class, () -> provisioning.openWallet(staff));
		assertThrows(IllegalArgumentException.class, () -> provisioning.openWallet(closed));
		assertEquals(0, jdbc.queryForObject("SELECT COUNT(*) FROM wallet", Integer.class));
	}

	@Test
	void closedAccountCannotReuseItsPreviouslyProvisionedWallet() {
		UUID accountId = addAccount("CUSTOMER", "ACTIVE");
		provisioning.openWallet(accountId);
		jdbc.update("UPDATE user_account SET account_status = 'CLOSED' WHERE user_id = ?", accountId);

		assertThrows(IllegalArgumentException.class, () -> provisioning.openWallet(accountId));
	}

	@Test
	void walletSchemaDoesNotStoreBalanceColumns() throws Exception {
		List<String> columns = jdbc.execute((java.sql.Connection connection) -> {
			try (var result = connection.getMetaData().getColumns(null, null, "WALLET", null)) {
				var names = new java.util.ArrayList<String>();
				while (result.next()) {
					names.add(result.getString("COLUMN_NAME").toLowerCase());
				}
				return names;
			}
		});

		assertFalse(columns.contains("balance"));
		assertFalse(columns.contains("available_balance"));
		assertFalse(columns.contains("held_balance"));
	}

	@Test
	void walletAndLegacyProjectionJoinAndRollBackWithTheOwningTransaction() {
		UUID accountId = addAccount("CUSTOMER", "ACTIVE");
		TransactionTemplate transaction = new TransactionTemplate(
				new DataSourceTransactionManager(dataSource));

		assertThrows(IllegalStateException.class, () -> transaction.execute(status -> {
			provisioning.openWallet(accountId);
			throw new IllegalStateException("rollback caller");
		}));

		assertEquals(0, jdbc.queryForObject("SELECT COUNT(*) FROM wallet", Integer.class));
		assertEquals(0, jdbc.queryForObject("SELECT COUNT(*) FROM payment_wallet", Integer.class));
	}

	private UUID addAccount(String type, String status) {
		UUID accountId = UUID.randomUUID();
		jdbc.update("INSERT INTO user_account(user_id, account_type, account_status) VALUES (?, ?, ?)",
				accountId, type, status);
		return accountId;
	}

	private AccountPort accountPort() {
		return new AccountPort() {
			@Override
			public AccountSnapshot findRequired(UUID accountId) {
				var accounts = jdbc.query("SELECT account_type, account_status FROM user_account "
						+ "WHERE user_id = ?", (result, row) -> new AccountSnapshot(accountId,
								AccountType.valueOf(result.getString(1)), AccountStatus.valueOf(result.getString(2)),
								VerificationLevel.BASIC, null), accountId);
				if (accounts.isEmpty()) {
					throw new IllegalArgumentException("account not found");
				}
				return accounts.getFirst();
			}

			@Override
			public void blockUntil(UUID accountId, java.time.Instant blockedUntil,
					String reason, String operationId) {
				throw new UnsupportedOperationException("not used by wallet tests");
			}
		};
	}

	private String walletType(UUID accountId) {
		return jdbc.queryForObject("SELECT wallet_type FROM wallet WHERE owner_user_id = ?",
				String.class, accountId);
	}

	private WalletData wallet(UUID accountId) {
		return jdbc.queryForObject("SELECT wallet_id, created_at FROM wallet WHERE owner_user_id = ?",
				(result, row) -> new WalletData(result.getObject(1, UUID.class),
						result.getTimestamp(2).toInstant()), accountId);
	}

	private record WalletData(UUID id, java.time.Instant createdAt) { }
}
