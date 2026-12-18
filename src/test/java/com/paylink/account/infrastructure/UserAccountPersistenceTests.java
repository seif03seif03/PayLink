package com.paylink.account.infrastructure;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;

import java.time.Instant;
import java.util.UUID;

import com.paylink.account.domain.AccountType;
import com.paylink.account.domain.StaffRole;
import com.paylink.account.domain.UserAccount;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.data.jpa.test.autoconfigure.DataJpaTest;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.boot.jpa.test.autoconfigure.TestEntityManager;

@DataJpaTest(properties = {"spring.flyway.enabled=false",
		"spring.jpa.hibernate.ddl-auto=create-drop"})
class UserAccountPersistenceTests {

	private static final Instant CREATED_AT = Instant.parse("2026-12-17T12:00:00Z");

	@Autowired
	private TestEntityManager entityManager;

	@Autowired
	private UserAccountRepository repository;

	@Test
	void persistsAccountAndMapsItBackToTheDomain() {
		UserAccount expected = account(UUID.randomUUID(), "+201012345678", "Nada Mostafa");

		repository.saveAndFlush(UserAccountEntity.from(expected));
		entityManager.clear();

		assertEquals(expected, repository.findByPhone(expected.phone()).orElseThrow().toDomain());
	}

	@Test
	void rejectsDuplicatePhoneNumbers() {
		repository.saveAndFlush(UserAccountEntity.from(
				account(UUID.randomUUID(), "+201012345678", "First")));
		UserAccount duplicate = account(UUID.randomUUID(), "+201012345678", "Second");

		assertThrows(DataIntegrityViolationException.class,
				() -> repository.saveAndFlush(UserAccountEntity.from(duplicate)));
	}

	@Test
	void persistsStaffRoleSeparatelyFromCustomerAndAgentTypes() {
		UserAccount expected = UserAccount.registerStaff(UUID.randomUUID(), "+201012345679",
				"Support User", "$2a$12$hash", StaffRole.SUPPORT, CREATED_AT);

		repository.saveAndFlush(UserAccountEntity.from(expected));
		entityManager.clear();

		assertEquals(expected, repository.findByPhone(expected.phone()).orElseThrow().toDomain());
	}

	private UserAccount account(UUID id, String phone, String name) {
		return UserAccount.register(id, phone, name, "$2a$12$hash", AccountType.CUSTOMER,
				CREATED_AT);
	}
}
