package com.paylink.wallet.application;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;

import java.math.BigDecimal;
import java.time.Instant;
import java.util.List;
import java.util.Optional;
import java.util.UUID;

import com.paylink.contracts.account.AccountPort;
import com.paylink.contracts.account.AccountSnapshot;
import com.paylink.contracts.account.AccountStatus;
import com.paylink.contracts.account.AccountType;
import com.paylink.contracts.account.VerificationLevel;
import com.paylink.contracts.common.Money;
import com.paylink.contracts.ledger.LedgerBalance;
import com.paylink.contracts.ledger.LedgerEntryPage;
import com.paylink.contracts.ledger.LedgerHistoryQuery;
import com.paylink.contracts.ledger.LedgerQueryPort;
import com.paylink.wallet.domain.Wallet;
import com.paylink.wallet.domain.WalletType;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

@ExtendWith(MockitoExtension.class)
class WalletQueryServiceTests {
	private static final Instant CREATED_AT = Instant.parse("2026-12-18T12:00:00Z");
	private static final UUID ACCOUNT_ID = UUID.randomUUID();
	private static final UUID WALLET_ID = UUID.randomUUID();

	@Mock
	private AccountPort accounts;

	@Mock
	private WalletDirectory wallets;

	@Mock
	private LedgerQueryPort ledger;

	private WalletQueryService service;

	@BeforeEach
	void setUp() {
		service = new WalletQueryService(accounts, wallets, ledger);
	}

	@Test
	void delegatesAvailableAndHeldBalanceToLedgerUsingOwnedWalletId() {
		givenAccount(AccountType.CUSTOMER);
		givenWallet(AccountType.CUSTOMER);
		when(ledger.balanceOf(WALLET_ID)).thenReturn(new LedgerBalance(WALLET_ID,
				Money.of(new BigDecimal("125.50")), Money.of(new BigDecimal("30.00"))));

		var balance = service.balanceOf(ACCOUNT_ID);

		assertEquals(WALLET_ID, balance.walletId());
		assertEquals(new BigDecimal("125.50"), balance.available().amount());
		assertEquals(new BigDecimal("30.00"), balance.held().amount());
	}

	@Test
	void scopesHistoryToTheAccountWalletAndPreservesRequestedPage() {
		givenAccount(AccountType.AGENT);
		givenWallet(AccountType.AGENT);
		LedgerEntryPage page = new LedgerEntryPage(List.of(), 1, 20, 0);
		when(ledger.history(new LedgerHistoryQuery(WALLET_ID, 1, 20))).thenReturn(page);

		assertEquals(page, service.history(ACCOUNT_ID, 1, 20));
		verify(ledger).history(new LedgerHistoryQuery(WALLET_ID, 1, 20));
	}

	@Test
	void rejectsStaffAndAccountsWithoutWalletsBeforeCallingLedger() {
		givenAccount(AccountType.STAFF);
		assertThrows(IllegalArgumentException.class, () -> service.balanceOf(ACCOUNT_ID));
		verifyNoInteractions(wallets, ledger);

		givenAccount(AccountType.CUSTOMER);
		when(wallets.findByAccountId(ACCOUNT_ID)).thenReturn(Optional.empty());
		assertThrows(WalletNotFoundException.class, () -> service.balanceOf(ACCOUNT_ID));
		verifyNoInteractions(ledger);
	}

	@Test
	void propagatesLedgerIntegrityErrorsWithoutRecalculatingBalance() {
		givenAccount(AccountType.CUSTOMER);
		givenWallet(AccountType.CUSTOMER);
		when(ledger.balanceOf(WALLET_ID)).thenThrow(new IllegalStateException("negative ledger balance"));

		assertThrows(IllegalStateException.class, () -> service.balanceOf(ACCOUNT_ID));
		verify(ledger, never()).history(org.mockito.ArgumentMatchers.any());
	}

	private void givenAccount(AccountType type) {
		when(accounts.findRequired(ACCOUNT_ID)).thenReturn(new AccountSnapshot(ACCOUNT_ID, type,
				AccountStatus.ACTIVE, VerificationLevel.BASIC, null));
	}

	private void givenWallet(AccountType type) {
		when(wallets.findByAccountId(ACCOUNT_ID)).thenReturn(Optional.of(new Wallet(WALLET_ID,
				ACCOUNT_ID, WalletType.valueOf(type.name()), "EGP", CREATED_AT)));
	}
}
