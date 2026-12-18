package com.paylink.account.application;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.inOrder;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import java.time.Clock;
import java.time.Instant;
import java.time.ZoneOffset;
import java.util.Optional;
import java.util.UUID;

import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;
import org.mockito.InOrder;
import org.springframework.security.crypto.password.PasswordEncoder;

import com.paylink.account.domain.UserAccount;
import com.paylink.contracts.audit.AuditPort;
import com.paylink.contracts.audit.AuditRecordCommand;
import com.paylink.contracts.wallet.WalletProvisioningPort;

class AccountRegistrationServiceTests {
	private static final Instant NOW = Instant.parse("2026-12-17T12:00:00Z");

	@Test
	void registersCustomerThenOpensWalletAndRecordsAudit() {
		UserAccountStore store = org.mockito.Mockito.mock(UserAccountStore.class);
		WalletProvisioningPort wallet = org.mockito.Mockito.mock(WalletProvisioningPort.class);
		AuditPort audit = org.mockito.Mockito.mock(AuditPort.class);
		PasswordEncoder passwords = org.mockito.Mockito.mock(PasswordEncoder.class);
		when(store.findByPhone("+201001234567")).thenReturn(Optional.empty());
		when(passwords.encode("secret-password")).thenReturn("bcrypt-hash");
		when(store.save(any())).thenAnswer(invocation -> invocation.getArgument(0));
		AccountRegistrationService service = service(store, wallet, audit, passwords);

		UUID accountId = service.registerCustomer(new RegisterCustomerCommand(
				"+201001234567", "Nada", "secret-password"));

		ArgumentCaptor<UserAccount> account = ArgumentCaptor.forClass(UserAccount.class);
		verify(store).save(account.capture());
		assertEquals("bcrypt-hash", account.getValue().passwordHash());
		assertNotNull(accountId);
		InOrder order = inOrder(store, wallet, audit);
		order.verify(store).save(any());
		order.verify(wallet).openWallet(accountId);
		ArgumentCaptor<AuditRecordCommand> command = ArgumentCaptor.forClass(AuditRecordCommand.class);
		order.verify(audit).record(command.capture());
		assertEquals(accountId, command.getValue().actorAccountId());
		assertEquals("ACCOUNT_REGISTERED", command.getValue().action());
		assertEquals(NOW, command.getValue().occurredAt());
		assertEquals("account-registration:" + accountId, command.getValue().operationId());
	}

	@Test
	void walletFailurePropagatesForTransactionRollback() {
		UserAccountStore store = org.mockito.Mockito.mock(UserAccountStore.class);
		WalletProvisioningPort wallet = org.mockito.Mockito.mock(WalletProvisioningPort.class);
		AuditPort audit = org.mockito.Mockito.mock(AuditPort.class);
		PasswordEncoder passwords = org.mockito.Mockito.mock(PasswordEncoder.class);
		when(store.findByPhone("+201001234567")).thenReturn(Optional.empty());
		when(passwords.encode("secret-password")).thenReturn("bcrypt-hash");
		when(store.save(any())).thenAnswer(invocation -> invocation.getArgument(0));
		org.mockito.Mockito.doThrow(new IllegalStateException("wallet unavailable"))
				.when(wallet).openWallet(any());
		AccountRegistrationService service = service(store, wallet, audit, passwords);

		assertThrows(IllegalStateException.class, () -> service.registerCustomer(
				new RegisterCustomerCommand("+201001234567", "Nada", "secret-password")));
		org.mockito.Mockito.verifyNoInteractions(audit);
	}

	@Test
	void auditFailurePropagatesForTransactionRollback() {
		UserAccountStore store = org.mockito.Mockito.mock(UserAccountStore.class);
		WalletProvisioningPort wallet = org.mockito.Mockito.mock(WalletProvisioningPort.class);
		AuditPort audit = org.mockito.Mockito.mock(AuditPort.class);
		PasswordEncoder passwords = org.mockito.Mockito.mock(PasswordEncoder.class);
		when(store.findByPhone("+201001234567")).thenReturn(Optional.empty());
		when(passwords.encode("secret-password")).thenReturn("bcrypt-hash");
		when(store.save(any())).thenAnswer(invocation -> invocation.getArgument(0));
		org.mockito.Mockito.doThrow(new IllegalStateException("audit unavailable"))
				.when(audit).record(any());
		AccountRegistrationService service = service(store, wallet, audit, passwords);

		assertThrows(IllegalStateException.class, () -> service.registerCustomer(
				new RegisterCustomerCommand("+201001234567", "Nada", "secret-password")));
		verify(wallet).openWallet(any());
	}

	@Test
	void rejectsDuplicatePhoneBeforeProvisioning() {
		UserAccountStore store = org.mockito.Mockito.mock(UserAccountStore.class);
		WalletProvisioningPort wallet = org.mockito.Mockito.mock(WalletProvisioningPort.class);
		AuditPort audit = org.mockito.Mockito.mock(AuditPort.class);
		PasswordEncoder passwords = org.mockito.Mockito.mock(PasswordEncoder.class);
		when(store.findByPhone("+201001234567")).thenReturn(Optional.of(org.mockito.Mockito.mock(UserAccount.class)));
		AccountRegistrationService service = service(store, wallet, audit, passwords);

		assertThrows(DuplicateAccountPhoneException.class, () -> service.registerCustomer(
				new RegisterCustomerCommand("+201001234567", "Nada", "secret-password")));
		org.mockito.Mockito.verifyNoInteractions(wallet, audit, passwords);
	}

	private AccountRegistrationService service(UserAccountStore store, WalletProvisioningPort wallet,
			AuditPort audit, PasswordEncoder passwords) {
		Clock clock = Clock.fixed(NOW, ZoneOffset.UTC);
		return new AccountRegistrationService(store, wallet, audit, passwords, clock);
	}
}
