package com.paylink.account.application;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;

import java.util.UUID;
import java.time.Instant;

import com.paylink.PaylinkTestPorts;
import com.paylink.account.domain.AccountType;
import com.paylink.account.domain.UserAccount;
import com.paylink.account.domain.VerificationRequest;
import com.paylink.account.domain.VerificationRequestStatus;
import com.paylink.account.infrastructure.AccountPortAdapter;
import com.paylink.contracts.account.AccountSnapshot;
import com.paylink.contracts.account.VerificationLevel;
import com.paylink.contracts.account.AccountStatus;
import com.paylink.contracts.audit.AuditPort;
import com.paylink.contracts.wallet.WalletProvisioningPort;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.boot.test.context.TestConfiguration;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Import;
import org.springframework.context.annotation.Primary;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.transaction.PlatformTransactionManager;
import org.springframework.transaction.support.TransactionTemplate;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.security.core.authority.SimpleGrantedAuthority;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.jwt;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

@SpringBootTest(properties = {"spring.datasource.url=jdbc:h2:mem:account-registration;DB_CLOSE_DELAY=-1",
		"spring.jpa.hibernate.ddl-auto=create-drop", "spring.flyway.enabled=false"})
@AutoConfigureMockMvc
@Import({PaylinkTestPorts.class, AccountRegistrationTransactionIntegrationTests.FailurePorts.class})
class AccountRegistrationTransactionIntegrationTests {
	@Autowired
	private AccountRegistrationService registration;
	@Autowired
	private AccountVerificationService verification;
	@Autowired
	private UserAccountStore accounts;
	@Autowired
	private AccountVerificationStore verificationRequests;
	@Autowired
	private AccountStatusService accountStatus;
	@Autowired
	private AccountPortAdapter accountPort;
	@Autowired
	private JdbcTemplate jdbc;
	@Autowired
	private FailureSwitch failures;
	@Autowired
	private PlatformTransactionManager transactionManager;
	@Autowired
	private MockMvc mvc;

	@BeforeEach
	void setUp() {
		jdbc.execute("CREATE TABLE IF NOT EXISTS payment_wallet (owner_id VARCHAR(255) PRIMARY KEY)");
		jdbc.execute("CREATE TABLE IF NOT EXISTS test_registration_audit ("
				+ "actor_id UUID, action VARCHAR(50) NOT NULL, operation_id VARCHAR(255) PRIMARY KEY)");
		jdbc.update("DELETE FROM payment_wallet");
		jdbc.update("DELETE FROM test_registration_audit");
		jdbc.update("DELETE FROM account_verification_request");
		jdbc.update("DELETE FROM user_account");
		failures.wallet = false;
		failures.audit = false;
	}

	@Test
	void successfulRegistrationCommitsAccountWalletAndAuditTogether() {
		UUID id = registration.registerCustomer(command("committed"));

		assertEquals(1, countAccount("committed"));
		assertEquals(1, countWallet(id));
		assertEquals(1, jdbc.queryForObject("SELECT COUNT(*) FROM test_registration_audit", Integer.class));
		String hash = jdbc.queryForObject("SELECT password_hash FROM user_account WHERE user_id = ?",
				String.class, id);
		assertNotEquals("correct-horse-battery", hash);
	}

	@Test
	void walletFailureRollsBackAccountAndAnyWalletWrite() {
		failures.wallet = true;

		assertThrows(IllegalStateException.class,
				() -> registration.registerCustomer(command("wallet-failure")));

		assertEquals(0, countAccount("wallet-failure"));
		assertEquals(0, jdbc.queryForObject("SELECT COUNT(*) FROM payment_wallet", Integer.class));
		assertEquals(0, jdbc.queryForObject("SELECT COUNT(*) FROM test_registration_audit", Integer.class));
	}

	@Test
	void auditFailureRollsBackAccountAndWallet() {
		failures.audit = true;

		assertThrows(IllegalStateException.class,
				() -> registration.registerCustomer(command("audit-failure")));

		assertEquals(0, countAccount("audit-failure"));
		assertEquals(0, jdbc.queryForObject("SELECT COUNT(*) FROM payment_wallet", Integer.class));
		assertEquals(0, jdbc.queryForObject("SELECT COUNT(*) FROM test_registration_audit", Integer.class));
	}

	@Test
	void callerRollbackAlsoRemovesAllRegistrationWrites() {
		TransactionTemplate transaction = new TransactionTemplate(transactionManager);
		assertThrows(IllegalStateException.class, () -> transaction.execute(status -> {
			registration.registerCustomer(command("caller-rollback"));
			throw new IllegalStateException("force outer rollback");
		}));

		assertEquals(0, countAccount("caller-rollback"));
		assertEquals(0, jdbc.queryForObject("SELECT COUNT(*) FROM payment_wallet", Integer.class));
		assertEquals(0, jdbc.queryForObject("SELECT COUNT(*) FROM test_registration_audit", Integer.class));
	}

	@Test
	void adminApprovalUpdatesVerificationAndAuditsAdminInOneTransaction() {
		UUID accountId = createCustomer("+201001231111");
		VerificationRequest request = verification.requestVerification(accountId, "SIM-ID-APPROVE");
		UUID adminId = UUID.randomUUID();

		verification.decideVerification(request.id(), adminId, true, "Identity confirmed");

		assertEquals(VerificationLevel.VERIFIED,
				accounts.findById(accountId).orElseThrow().verificationLevel());
		assertEquals(1, jdbc.queryForObject("SELECT COUNT(*) FROM test_registration_audit "
				+ "WHERE actor_id = ? AND action = 'ACCOUNT_VERIFICATION_APPROVED'",
				Integer.class, adminId));
	}

	@Test
	void auditFailureRollsBackApprovalAndRequestDecision() {
		UUID accountId = createCustomer("+201001231112");
		VerificationRequest request = verification.requestVerification(accountId, "SIM-ID-ROLLBACK");
		failures.audit = true;

		assertThrows(IllegalStateException.class,
				() -> verification.decideVerification(request.id(), UUID.randomUUID(), true, "Approved"));

		assertEquals(VerificationLevel.BASIC,
				accounts.findById(accountId).orElseThrow().verificationLevel());
		assertEquals(VerificationRequestStatus.PENDING,
				verificationRequests.findById(request.id()).orElseThrow().status());
		assertEquals(0, jdbc.queryForObject("SELECT COUNT(*) FROM test_registration_audit",
				Integer.class));
	}

	@Test
	void accountPortReturnsStatusAndTemporaryBlockExpiry() {
		UUID accountId = createCustomer("+201001231113");
		Instant blockedUntil = Instant.parse("2099-01-01T00:00:00Z");
		accountStatus.blockUntil(accountId, blockedUntil, "VELOCITY_LIMIT_EXCEEDED", "attempt-block");

		AccountSnapshot snapshot = accountPort.findRequired(accountId);

		assertEquals(AccountStatus.BLOCKED, snapshot.status());
		assertEquals(blockedUntil, snapshot.blockedUntil());
	}

	@Test
	void accountBlockRollsBackWhenAuditFails() {
		UUID accountId = createCustomer("+201001231114");
		failures.audit = true;

		assertThrows(IllegalStateException.class, () -> accountStatus.blockBySupport(accountId,
				null, "Support investigation", "support-block-rollback", UUID.randomUUID()));

		assertEquals(AccountStatus.ACTIVE, accountPort.findRequired(accountId).status());
		assertEquals(0, jdbc.queryForObject("SELECT COUNT(*) FROM test_registration_audit",
				Integer.class));
	}

	@Test
	void supportBlockEndpointsRequireSupportRole() throws Exception {
		UUID accountId = UUID.randomUUID();
		String path = "/api/support/accounts/" + accountId + "/block";
		String body = "{\"blockedUntil\":null,\"reason\":\"Investigation\","
				+ "\"operationId\":\"security-check\"}";
		mvc.perform(post(path).contentType("application/json").content(body))
				.andExpect(status().isUnauthorized());
		mvc.perform(post(path).with(jwt().jwt(token -> token.subject(UUID.randomUUID().toString()))
					.authorities(new SimpleGrantedAuthority("ROLE_CUSTOMER")))
				.contentType("application/json").content(body))
				.andExpect(status().isForbidden());
		mvc.perform(post(path).with(jwt().jwt(token -> token.subject(UUID.randomUUID().toString()))
					.authorities(new SimpleGrantedAuthority("ROLE_SUPPORT")))
				.contentType("application/json").content(body))
				.andExpect(status().isNotFound());
	}

	private UUID createCustomer(String phone) {
		UUID id = UUID.randomUUID();
		accounts.save(UserAccount.register(id, phone, "Verification Customer", "hashed-password",
				AccountType.CUSTOMER, java.time.Instant.parse("2026-12-18T12:00:00Z")));
		return id;
	}

	private int countAccount(String suffix) {
		return jdbc.queryForObject("SELECT COUNT(*) FROM user_account WHERE phone = ?", Integer.class,
				"+20100123" + suffix);
	}

	private int countWallet(UUID accountId) {
		return jdbc.queryForObject("SELECT COUNT(*) FROM payment_wallet WHERE owner_id = ?", Integer.class,
				accountId.toString());
	}

	private RegisterCustomerCommand command(String suffix) {
		return new RegisterCustomerCommand("+20100123" + suffix, "Test Customer",
				"correct-horse-battery");
	}

	@TestConfiguration(proxyBeanMethods = false)
	static class FailurePorts {
		@Bean
		FailureSwitch registrationFailureSwitch() {
			return new FailureSwitch();
		}

		@Bean
		@Primary
		WalletProvisioningPort walletProvisioningPort(JdbcTemplate jdbc, FailureSwitch failures) {
			return accountId -> {
				jdbc.update("INSERT INTO payment_wallet(owner_id) VALUES (?)", accountId.toString());
				if (failures.wallet) {
					throw new IllegalStateException("wallet provisioning failed");
				}
			};
		}

		@Bean
		@Primary
		AuditPort auditPort(JdbcTemplate jdbc, FailureSwitch failures) {
			return command -> {
				jdbc.update("INSERT INTO test_registration_audit(actor_id, action, operation_id) VALUES (?, ?, ?)",
						command.actorAccountId(), command.action(), command.operationId());
				if (failures.audit) {
					throw new IllegalStateException("audit recording failed");
				}
			};
		}
	}

	static class FailureSwitch {
		boolean wallet;
		boolean audit;
	}
}
