package com.paylink.account.domain;

import java.time.Instant;
import java.util.Objects;
import java.util.UUID;

import com.paylink.contracts.account.AccountStatus;
import com.paylink.contracts.account.VerificationLevel;

/** Account identity and lifecycle data. Password hashes are intentionally omitted from logs. */
public final class UserAccount {

	private final UUID id;
	private final String phone;
	private final String displayName;
	private final String passwordHash;
	private final AccountType type;
	private final StaffRole staffRole;
	private final VerificationLevel verificationLevel;
	private final AccountStatus status;
	private final Instant blockedUntil;
	private final Instant createdAt;

	private UserAccount(UUID id, String phone, String displayName, String passwordHash,
			AccountType type, StaffRole staffRole, VerificationLevel verificationLevel,
			AccountStatus status,
			Instant blockedUntil, Instant createdAt) {
		this.id = Objects.requireNonNull(id, "id must not be null");
		this.phone = requireText("phone", phone, 32);
		this.displayName = requireText("displayName", displayName, 100);
		this.passwordHash = requireText("passwordHash", passwordHash, 255);
		this.type = Objects.requireNonNull(type, "type must not be null");
		this.staffRole = staffRole;
		if (type == AccountType.STAFF && staffRole == null) {
			throw new IllegalArgumentException("staffRole is required for STAFF accounts");
		}
		if (type != AccountType.STAFF && staffRole != null) {
			throw new IllegalArgumentException("staffRole is only valid for STAFF accounts");
		}
		this.verificationLevel = Objects.requireNonNull(verificationLevel,
				"verificationLevel must not be null");
		this.status = Objects.requireNonNull(status, "status must not be null");
		this.blockedUntil = blockedUntil;
		this.createdAt = Objects.requireNonNull(createdAt, "createdAt must not be null");
		if (status != AccountStatus.BLOCKED && blockedUntil != null) {
			throw new IllegalArgumentException("blockedUntil requires BLOCKED status");
		}
	}

	public static UserAccount register(UUID id, String phone, String displayName,
			String passwordHash, AccountType type, Instant createdAt) {
		return new UserAccount(id, phone, displayName, passwordHash, type,
				null, VerificationLevel.BASIC, AccountStatus.ACTIVE, null, createdAt);
	}

	public static UserAccount registerStaff(UUID id, String phone, String displayName,
			String passwordHash, StaffRole staffRole, Instant createdAt) {
		return new UserAccount(id, phone, displayName, passwordHash, AccountType.STAFF,
				Objects.requireNonNull(staffRole, "staffRole must not be null"),
				VerificationLevel.BASIC, AccountStatus.ACTIVE, null, createdAt);
	}

	public static UserAccount restore(UUID id, String phone, String displayName,
			String passwordHash, AccountType type, StaffRole staffRole,
			VerificationLevel verificationLevel,
			AccountStatus status, Instant blockedUntil, Instant createdAt) {
		return new UserAccount(id, phone, displayName, passwordHash, type, staffRole,
				verificationLevel,
				status, blockedUntil, createdAt);
	}

	private static String requireText(String field, String value, int maxLength) {
		if (value == null || value.isBlank()) {
			throw new IllegalArgumentException(field + " must not be blank");
		}
		if (value.length() > maxLength) {
			throw new IllegalArgumentException(field + " must not exceed " + maxLength
					+ " characters");
		}
		return value;
	}

	public UUID id() {
		return id;
	}

	public String phone() {
		return phone;
	}

	public String displayName() {
		return displayName;
	}

	public String passwordHash() {
		return passwordHash;
	}

	public AccountType type() {
		return type;
	}

	public StaffRole staffRole() {
		return staffRole;
	}

	public VerificationLevel verificationLevel() {
		return verificationLevel;
	}

	public AccountStatus status() {
		return status;
	}

	public Instant blockedUntil() {
		return blockedUntil;
	}

	public Instant createdAt() {
		return createdAt;
	}

	public UserAccount updateDisplayName(String updatedDisplayName) {
		return new UserAccount(id, phone, updatedDisplayName, passwordHash, type, staffRole,
				verificationLevel, status, blockedUntil, createdAt);
	}

	public UserAccount markVerified() {
		if (type != AccountType.CUSTOMER || status != AccountStatus.ACTIVE
				|| verificationLevel != VerificationLevel.BASIC) {
			throw new IllegalStateException("Only active BASIC customers can be verified");
		}
		return new UserAccount(id, phone, displayName, passwordHash, type, staffRole,
				VerificationLevel.VERIFIED, status, blockedUntil, createdAt);
	}

	public UserAccount blockUntil(Instant until) {
		if (status == AccountStatus.CLOSED) {
			throw new IllegalStateException("Closed accounts cannot be blocked");
		}
		return new UserAccount(id, phone, displayName, passwordHash, type, staffRole,
				verificationLevel, AccountStatus.BLOCKED, until, createdAt);
	}

	public UserAccount unblock() {
		if (status == AccountStatus.CLOSED) {
			throw new IllegalStateException("Closed accounts cannot be unblocked");
		}
		return new UserAccount(id, phone, displayName, passwordHash, type, staffRole,
				verificationLevel, AccountStatus.ACTIVE, null, createdAt);
	}

	public AccountStatus effectiveStatus(Instant at) {
		if (status == AccountStatus.BLOCKED && blockedUntil != null && !blockedUntil.isAfter(at)) {
			return AccountStatus.ACTIVE;
		}
		return status;
	}

	@Override
	public boolean equals(Object other) {
		if (this == other) {
			return true;
		}
		if (!(other instanceof UserAccount account)) {
			return false;
		}
		return id.equals(account.id) && phone.equals(account.phone)
				&& displayName.equals(account.displayName)
				&& passwordHash.equals(account.passwordHash) && type == account.type
				&& staffRole == account.staffRole
				&& verificationLevel == account.verificationLevel && status == account.status
				&& Objects.equals(blockedUntil, account.blockedUntil)
				&& createdAt.equals(account.createdAt);
	}

	@Override
	public int hashCode() {
		return Objects.hash(id, phone, displayName, passwordHash, type, staffRole,
				verificationLevel, status, blockedUntil, createdAt);
	}

	@Override
	public String toString() {
		return "UserAccount[id=" + id + ", type=" + type + ", status=" + status
				+ ", verificationLevel=" + verificationLevel + "]";
	}
}
