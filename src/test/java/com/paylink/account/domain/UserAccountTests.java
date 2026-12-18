package com.paylink.account.domain;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertThrows;

import java.time.Instant;
import java.util.UUID;

import com.paylink.contracts.account.AccountStatus;
import com.paylink.contracts.account.VerificationLevel;
import org.junit.jupiter.api.Test;

class UserAccountTests {

	private static final UUID ACCOUNT_ID = UUID.fromString(
			"264b2608-c1d7-4cd8-9907-b964d2a14e89");
	private static final Instant CREATED_AT = Instant.parse("2026-12-17T12:00:00Z");
	private static final String PASSWORD_HASH = "$2a$12$not-a-real-hash-for-tests";

	@Test
	void newCustomerStartsActiveAndBasic() {
		UserAccount account = UserAccount.register(ACCOUNT_ID, "+201012345678", "Nada Mostafa",
				PASSWORD_HASH, AccountType.CUSTOMER, CREATED_AT);

		assertEquals(ACCOUNT_ID, account.id());
		assertEquals("+201012345678", account.phone());
		assertEquals("Nada Mostafa", account.displayName());
		assertEquals(AccountType.CUSTOMER, account.type());
		assertEquals(VerificationLevel.BASIC, account.verificationLevel());
		assertEquals(AccountStatus.ACTIVE, account.status());
		assertEquals(CREATED_AT, account.createdAt());
	}

	@Test
	void newAgentStartsActiveAndBasic() {
		UserAccount account = UserAccount.register(ACCOUNT_ID, "+201012345678", "Agent Shop",
				PASSWORD_HASH, AccountType.AGENT, CREATED_AT);

		assertEquals(AccountType.AGENT, account.type());
		assertEquals(VerificationLevel.BASIC, account.verificationLevel());
		assertEquals(AccountStatus.ACTIVE, account.status());
	}

	@Test
	void staffAccountRequiresAnExplicitSupportedRole() {
		UserAccount account = UserAccount.registerStaff(ACCOUNT_ID, "+201012345678",
				"Support User", PASSWORD_HASH, StaffRole.SUPPORT, CREATED_AT);

		assertEquals(AccountType.STAFF, account.type());
		assertEquals(StaffRole.SUPPORT, account.staffRole());
		assertEquals(AccountStatus.ACTIVE, account.status());
		assertThrows(NullPointerException.class, () -> UserAccount.registerStaff(ACCOUNT_ID,
				"+201012345678", "Support User", PASSWORD_HASH, null, CREATED_AT));
	}

	@Test
	void blockedUntilIsOnlyValidForBlockedAccounts() {
		assertThrows(IllegalArgumentException.class, () -> UserAccount.restore(ACCOUNT_ID,
				"+201012345678", "Name", PASSWORD_HASH, AccountType.CUSTOMER, null,
				VerificationLevel.BASIC, AccountStatus.ACTIVE, CREATED_AT.plusSeconds(60),
				CREATED_AT));
	}

	@Test
	void rejectsMissingRequiredFields() {
		assertThrows(NullPointerException.class, () -> UserAccount.register(null,
				"+201012345678", "Name", PASSWORD_HASH, AccountType.CUSTOMER, CREATED_AT));
		assertThrows(IllegalArgumentException.class, () -> UserAccount.register(ACCOUNT_ID,
				" ", "Name", PASSWORD_HASH, AccountType.CUSTOMER, CREATED_AT));
		assertThrows(IllegalArgumentException.class, () -> UserAccount.register(ACCOUNT_ID,
				"+201012345678", " ", PASSWORD_HASH, AccountType.CUSTOMER, CREATED_AT));
		assertThrows(IllegalArgumentException.class, () -> UserAccount.register(ACCOUNT_ID,
				"+201012345678", "Name", " ", AccountType.CUSTOMER, CREATED_AT));
		assertThrows(NullPointerException.class, () -> UserAccount.register(ACCOUNT_ID,
				"+201012345678", "Name", PASSWORD_HASH, null, CREATED_AT));
		assertThrows(NullPointerException.class, () -> UserAccount.register(ACCOUNT_ID,
				"+201012345678", "Name", PASSWORD_HASH, AccountType.CUSTOMER, null));
	}

	@Test
	void rejectsFieldsThatExceedDatabaseLimits() {
		assertThrows(IllegalArgumentException.class, () -> UserAccount.register(ACCOUNT_ID,
				"x".repeat(33), "Name", PASSWORD_HASH, AccountType.CUSTOMER, CREATED_AT));
		assertThrows(IllegalArgumentException.class, () -> UserAccount.register(ACCOUNT_ID,
				"+201012345678", "N".repeat(101), PASSWORD_HASH, AccountType.CUSTOMER, CREATED_AT));
		assertThrows(IllegalArgumentException.class, () -> UserAccount.register(ACCOUNT_ID,
				"+201012345678", "Name", "h".repeat(256), AccountType.CUSTOMER, CREATED_AT));
	}

	@Test
	void diagnosticsDoNotExposePasswordHash() {
		UserAccount account = UserAccount.register(ACCOUNT_ID, "+201012345678", "Name",
				PASSWORD_HASH, AccountType.CUSTOMER, CREATED_AT);

		assertFalse(account.toString().contains(PASSWORD_HASH));
	}
}
