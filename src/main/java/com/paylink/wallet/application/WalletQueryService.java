package com.paylink.wallet.application;

import java.util.Objects;
import java.util.UUID;

import com.paylink.contracts.account.AccountPort;
import com.paylink.contracts.account.AccountSnapshot;
import com.paylink.contracts.account.AccountType;
import com.paylink.contracts.ledger.LedgerHistoryQuery;
import com.paylink.contracts.ledger.LedgerQueryPort;
import com.paylink.contracts.wallet.WalletBalance;
import com.paylink.contracts.wallet.WalletQueryPort;
import com.paylink.wallet.domain.Wallet;
import com.paylink.wallet.domain.WalletType;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
public class WalletQueryService implements WalletQueryPort {
	private final AccountPort accounts;
	private final WalletDirectory wallets;
	private final LedgerQueryPort ledger;

	public WalletQueryService(AccountPort accounts, WalletDirectory wallets, LedgerQueryPort ledger) {
		this.accounts = Objects.requireNonNull(accounts, "accounts must not be null");
		this.wallets = Objects.requireNonNull(wallets, "wallets must not be null");
		this.ledger = Objects.requireNonNull(ledger, "ledger must not be null");
	}

	@Override
	@Transactional(readOnly = true)
	public WalletBalance balanceOf(UUID accountId) {
		UUID walletId = walletId(accountId);
		var balance = ledger.balanceOf(walletId);
		return new WalletBalance(walletId, balance.available(), balance.held());
	}

	@Override
	@Transactional(readOnly = true)
	public com.paylink.contracts.ledger.LedgerEntryPage history(UUID accountId, int page, int size) {
		UUID walletId = walletId(accountId);
		return ledger.history(new LedgerHistoryQuery(walletId, page, size));
	}

	private UUID walletId(UUID accountId) {
		Objects.requireNonNull(accountId, "accountId must not be null");
		AccountSnapshot account = accounts.findRequired(accountId);
		if (account.accountType() != AccountType.CUSTOMER && account.accountType() != AccountType.AGENT) {
			throw new IllegalArgumentException("Only customer and agent accounts have wallet access");
		}
		Wallet wallet = wallets.findByAccountId(accountId)
				.orElseThrow(() -> new WalletNotFoundException(accountId));
		if (!accountId.equals(wallet.ownerAccountId())
				|| wallet.type() != WalletType.valueOf(account.accountType().name())) {
			throw new IllegalStateException("Wallet ownership does not match the account");
		}
		return wallet.id();
	}
}
