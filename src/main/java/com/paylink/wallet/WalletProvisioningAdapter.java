package com.paylink.wallet;

import java.sql.Timestamp;
import java.time.Clock;
import java.util.List;
import java.util.Objects;
import java.util.UUID;

import com.paylink.contracts.account.AccountPort;
import com.paylink.contracts.account.AccountSnapshot;
import com.paylink.contracts.account.AccountType;
import com.paylink.contracts.account.AccountStatus;
import com.paylink.contracts.wallet.WalletProvisioningPort;
import com.paylink.wallet.domain.Wallet;
import com.paylink.wallet.domain.WalletType;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.jdbc.core.ConnectionCallback;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Repository;
import org.springframework.transaction.annotation.Transactional;

/** Wallet-owned entry point for creating the empty wallet row. */
@Repository
@Transactional
public class WalletProvisioningAdapter implements WalletProvisioningPort {
	private final JdbcTemplate jdbc;
	private final Clock clock;
	private final AccountPort accounts;
	private final boolean h2;

	@Autowired
	public WalletProvisioningAdapter(JdbcTemplate jdbc, Clock clock, AccountPort accounts) {
		this.jdbc = jdbc;
		this.clock = clock;
		this.accounts = accounts;
		this.h2 = Boolean.TRUE.equals(jdbc.execute((ConnectionCallback<Boolean>) connection ->
				"H2".equalsIgnoreCase(connection.getMetaData().getDatabaseProductName())));
	}

	@Override
	public void openWallet(UUID accountId) {
		Objects.requireNonNull(accountId, "accountId must not be null");
		AccountSnapshot owner = requiredOwner(accountId);
		WalletType type = walletType(owner.accountType());
		List<Wallet> existing = jdbc.query("""
				SELECT wallet_id, owner_user_id, wallet_type, currency, created_at, wallet_code
				FROM wallet WHERE owner_user_id = ?
				""", (result, row) -> new Wallet(result.getObject("wallet_id", UUID.class),
					result.getObject("owner_user_id", UUID.class),
					WalletType.valueOf(result.getString("wallet_type")),
					result.getString("currency"), result.getTimestamp("created_at").toInstant(),
					result.getString("wallet_code")), accountId);
		if (!existing.isEmpty()) {
			if (existing.getFirst().type() != type) {
				throw new IllegalStateException("Wallet type does not match its account type");
			}
			ensurePaymentWallet(accountId.toString());
			return;
		}
		Wallet wallet = new Wallet(UUID.randomUUID(), accountId, type, "EGP", clock.instant(), null);
		if (h2) {
			jdbc.update("""
					MERGE INTO wallet (wallet_id, owner_user_id, wallet_type, currency, created_at, wallet_code)
					KEY (owner_user_id) VALUES (?, ?, ?, ?, ?, NULL)
					""", wallet.id(), wallet.ownerAccountId(), wallet.type().name(), wallet.currency(),
				Timestamp.from(wallet.createdAt()));
		} else {
			jdbc.update("""
					INSERT INTO wallet (wallet_id, owner_user_id, wallet_type, currency, created_at, wallet_code)
					VALUES (?, ?, ?, ?, ?, NULL) ON CONFLICT (owner_user_id) DO NOTHING
					""", wallet.id(), wallet.ownerAccountId(), wallet.type().name(), wallet.currency(),
			Timestamp.from(wallet.createdAt()));
		}
		ensurePaymentWallet(accountId.toString());
	}

	Wallet openSystemWallet(String walletCode) {
		if (!"BILLER_CLEARING".equals(walletCode) && !"PAYLINK_REVENUE".equals(walletCode)) {
			throw new IllegalArgumentException("Unsupported system wallet code");
		}
		List<Wallet> existing = jdbc.query("""
				SELECT wallet_id, owner_user_id, wallet_type, currency, created_at, wallet_code
				FROM wallet WHERE wallet_code = ?
				""", (result, row) -> new Wallet(result.getObject("wallet_id", UUID.class),
					result.getObject("owner_user_id", UUID.class),
					WalletType.valueOf(result.getString("wallet_type")),
					result.getString("currency"), result.getTimestamp("created_at").toInstant(),
					result.getString("wallet_code")), walletCode);
		if (!existing.isEmpty()) {
			return existing.getFirst();
		}
		Wallet wallet = new Wallet(UUID.randomUUID(), null, WalletType.SYSTEM, "EGP",
				clock.instant(), walletCode);
		if (h2) {
			jdbc.update("""
					MERGE INTO wallet (wallet_id, owner_user_id, wallet_type, currency, created_at, wallet_code)
					KEY (wallet_code) VALUES (?, NULL, ?, ?, ?, ?)
					""", wallet.id(), wallet.type().name(), wallet.currency(),
				Timestamp.from(wallet.createdAt()), wallet.walletCode());
		} else {
			jdbc.update("""
					INSERT INTO wallet (wallet_id, owner_user_id, wallet_type, currency, created_at, wallet_code)
					VALUES (?, NULL, ?, ?, ?, ?) ON CONFLICT (wallet_code) DO NOTHING
					""", wallet.id(), wallet.type().name(), wallet.currency(),
				Timestamp.from(wallet.createdAt()), wallet.walletCode());
		}
		return jdbc.queryForObject("""
				SELECT wallet_id, owner_user_id, wallet_type, currency, created_at, wallet_code
				FROM wallet WHERE wallet_code = ?
				""", (result, row) -> new Wallet(result.getObject("wallet_id", UUID.class),
					result.getObject("owner_user_id", UUID.class),
					WalletType.valueOf(result.getString("wallet_type")),
					result.getString("currency"), result.getTimestamp("created_at").toInstant(),
					result.getString("wallet_code")), walletCode);
	}

	void ensureWallet(String ownerId) {
		openWallet(UUID.fromString(ownerId));
	}

	void validateActiveAccount(UUID accountId) {
		if (requiredOwner(accountId).status() != AccountStatus.ACTIVE) {
			throw new IllegalStateException("Blocked or closed accounts cannot move wallet funds");
		}
	}

	private AccountSnapshot requiredOwner(UUID accountId) {
		AccountSnapshot owner = accounts.findRequired(accountId);
		if (owner.status() == AccountStatus.CLOSED) {
			throw new IllegalArgumentException("closed accounts cannot use a wallet");
		}
		return owner;
	}

	private WalletType walletType(AccountType accountType) {
		if (accountType != AccountType.CUSTOMER && accountType != AccountType.AGENT) {
			throw new IllegalArgumentException("Only customer and agent accounts may own wallets");
		}
		return WalletType.valueOf(accountType.name());
	}

	private void ensurePaymentWallet(String ownerId) {
		String sql = h2
				? "MERGE INTO payment_wallet (owner_id) KEY (owner_id) VALUES (?)"
				: "INSERT INTO payment_wallet (owner_id) VALUES (?) ON CONFLICT (owner_id) DO NOTHING";
		jdbc.update(sql, ownerId);
	}
}
