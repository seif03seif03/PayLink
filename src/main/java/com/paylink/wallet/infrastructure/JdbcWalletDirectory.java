package com.paylink.wallet.infrastructure;

import java.util.Optional;
import java.util.UUID;

import com.paylink.wallet.application.WalletDirectory;
import com.paylink.wallet.domain.Wallet;
import com.paylink.wallet.domain.WalletType;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Repository;

@Repository
class JdbcWalletDirectory implements WalletDirectory {
	private final JdbcTemplate jdbc;

	JdbcWalletDirectory(JdbcTemplate jdbc) {
		this.jdbc = jdbc;
	}

	@Override
	public Optional<Wallet> findByAccountId(UUID accountId) {
		return jdbc.query("""
				SELECT wallet_id, owner_user_id, wallet_type, currency, created_at, wallet_code
				FROM wallet WHERE owner_user_id = ?
				""", (result, row) -> new Wallet(result.getObject("wallet_id", UUID.class),
					result.getObject("owner_user_id", UUID.class),
					WalletType.valueOf(result.getString("wallet_type")),
					result.getString("currency"), result.getTimestamp("created_at").toInstant(),
					result.getString("wallet_code")), accountId)
				.stream().findFirst();
	}

	@Override
	public Optional<Wallet> findSystemWallet(String walletCode) {
		return jdbc.query("""
				SELECT wallet_id, owner_user_id, wallet_type, currency, created_at, wallet_code
				FROM wallet WHERE wallet_code = ?
				""", (result, row) -> new Wallet(result.getObject("wallet_id", UUID.class),
					result.getObject("owner_user_id", UUID.class),
					WalletType.valueOf(result.getString("wallet_type")),
					result.getString("currency"), result.getTimestamp("created_at").toInstant(),
					result.getString("wallet_code")), walletCode).stream().findFirst();
	}
}
