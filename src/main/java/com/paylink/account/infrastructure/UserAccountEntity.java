package com.paylink.account.infrastructure;

import java.time.Instant;
import java.util.UUID;

import com.paylink.account.domain.AccountType;
import com.paylink.account.domain.StaffRole;
import com.paylink.account.domain.UserAccount;
import com.paylink.contracts.account.AccountStatus;
import com.paylink.contracts.account.VerificationLevel;
import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.Id;
import jakarta.persistence.Table;

@Entity
@Table(name = "user_account")
class UserAccountEntity {

	@Id
	@Column(name = "user_id", nullable = false, updatable = false)
	private UUID id;

	@Column(nullable = false, unique = true, length = 32)
	private String phone;

	@Column(name = "display_name", nullable = false, length = 100)
	private String displayName;

	@Column(name = "password_hash", nullable = false, length = 255)
	private String passwordHash;

	@Enumerated(EnumType.STRING)
	@Column(name = "account_type", nullable = false, length = 20)
	private AccountType type;

	@Enumerated(EnumType.STRING)
	@Column(name = "staff_role", length = 20)
	private StaffRole staffRole;

	@Enumerated(EnumType.STRING)
	@Column(name = "verification_level", nullable = false, length = 20)
	private VerificationLevel verificationLevel;

	@Enumerated(EnumType.STRING)
	@Column(name = "account_status", nullable = false, length = 20)
	private AccountStatus status;

	@Column(name = "blocked_until")
	private Instant blockedUntil;

	@Column(name = "created_at", nullable = false, updatable = false)
	private Instant createdAt;

	protected UserAccountEntity() {
	}

	private UserAccountEntity(UserAccount account) {
		id = account.id();
		phone = account.phone();
		displayName = account.displayName();
		passwordHash = account.passwordHash();
		type = account.type();
		staffRole = account.staffRole();
		verificationLevel = account.verificationLevel();
		status = account.status();
		blockedUntil = account.blockedUntil();
		createdAt = account.createdAt();
	}

	static UserAccountEntity from(UserAccount account) {
		return new UserAccountEntity(account);
	}

	UserAccount toDomain() {
		return UserAccount.restore(id, phone, displayName, passwordHash, type, staffRole,
				verificationLevel, status, blockedUntil, createdAt);
	}
}
