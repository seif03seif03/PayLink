package com.paylink.wallet;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.doAnswer;

import java.math.BigDecimal;
import java.util.List;
import java.util.UUID;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.Executors;
import java.util.concurrent.TimeUnit;

import com.paylink.contracts.common.Money;
import com.paylink.contracts.ledger.LedgerBucket;
import com.paylink.contracts.ledger.LedgerEntryPosting;
import com.paylink.contracts.ledger.LedgerEntryType;
import com.paylink.contracts.ledger.LedgerPort;
import com.paylink.contracts.ledger.LedgerPostingCommand;
import com.paylink.contracts.wallet.CaptureFundsCommand;
import com.paylink.contracts.wallet.HoldFundsCommand;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.condition.EnabledIfEnvironmentVariable;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.test.context.DynamicPropertyRegistry;
import org.springframework.test.context.DynamicPropertySource;
import org.springframework.test.context.bean.override.mockito.MockitoSpyBean;

/** Verifies independent captures remain atomic without serializing credit-only system wallets. */
@EnabledIfEnvironmentVariable(named = "PAYLINK_HARD_CASES_DB_URL", matches = ".+")
@SpringBootTest(properties = {"spring.flyway.enabled=true", "spring.jpa.hibernate.ddl-auto=validate",
		"spring.sql.init.mode=never", "paylink.execution.enabled=false", "paylink.notifications.poll-delay=PT24H"})
class PostgresConcurrentCaptureTests {
	@Autowired JdbcTemplate db;
	@Autowired PaymentWalletAdapter wallet;
	@Autowired WalletProvisioningAdapter provisioner;
	@MockitoSpyBean LedgerPort ledger;

	@DynamicPropertySource
	static void database(DynamicPropertyRegistry properties) {
		properties.add("spring.datasource.url", () -> System.getenv("PAYLINK_HARD_CASES_DB_URL"));
		properties.add("spring.datasource.username", () -> System.getenv("PAYLINK_HARD_CASES_DB_USER"));
		properties.add("spring.datasource.password", () -> System.getenv("PAYLINK_HARD_CASES_DB_PASSWORD"));
	}

	@Test
	void independentCapturesCanPostConcurrentlyAndCreditEverySystemMovement() throws Exception {
		provisioner.openSystemWallet("BILLER_CLEARING");
		provisioner.openSystemWallet("PAYLINK_REVENUE");
		var first = preparedPayment();
		var second = preparedPayment();
		var bothPosting = new CountDownLatch(2);
		doAnswer(invocation -> {
			LedgerPostingCommand command = invocation.getArgument(0);
			if ("Payment captured".equals(command.reason())) {
				bothPosting.countDown();
				if (!bothPosting.await(5, TimeUnit.SECONDS)) {
					throw new IllegalStateException("Independent captures did not reach the ledger concurrently");
				}
			}
			return invocation.callRealMethod();
		}).when(ledger).post(any());
		try (var workers = Executors.newFixedThreadPool(2)) {
			var firstResult = workers.submit(() -> wallet.capture(capture(first.payment())));
			var secondResult = workers.submit(() -> wallet.capture(capture(second.payment())));
			firstResult.get(15, TimeUnit.SECONDS);
			secondResult.get(15, TimeUnit.SECONDS);
		}
		assertEquals(new BigDecimal("0.00"), wallet.balanceOf(first.owner()).held().amount());
		assertEquals(new BigDecimal("0.00"), wallet.balanceOf(second.owner()).held().amount());
		assertEquals(2, db.queryForObject("select count(*) from ledger_entry where payment_id in (?, ?) "
				+ "and entry_type='CAPTURE'", Integer.class, first.payment(), second.payment()));
		assertEquals(2, db.queryForObject("select count(*) from ledger_entry where payment_id in (?, ?) "
				+ "and entry_type='BILLER_SETTLEMENT'", Integer.class, first.payment(), second.payment()));
		assertEquals(2, db.queryForObject("select count(*) from ledger_entry where payment_id in (?, ?) "
				+ "and entry_type='PAYLINK_FEE_INCOME'", Integer.class, first.payment(), second.payment()));
	}

	private Prepared preparedPayment() {
		UUID owner = UUID.randomUUID();
		UUID payment = UUID.randomUUID();
		db.update("insert into user_account(user_id,phone,display_name,password_hash,account_type,"
				+ "verification_level,account_status,created_at) values (?,?,'Test','test','CUSTOMER',"
				+ "'BASIC','ACTIVE',current_timestamp)", owner, "concurrent-" + owner.toString().substring(0, 16));
		provisioner.openWallet(owner);
		UUID walletId = db.queryForObject("select wallet_id from wallet where owner_user_id=?", UUID.class, owner);
		db.update("insert into payment_record(payment_id,payment_reference,owner_id,service_id,biller_code,"
				+ "biller_reference,bill_amount,fee_amount,total_amount,status,created_at,updated_at) "
				+ "values (?,?,?,?,'ELECTROCO','test',10,1,11,'FUNDS_HELD',current_timestamp,current_timestamp)",
				payment, "PAY-" + payment, owner.toString(), UUID.randomUUID());
		ledger.post(new LedgerPostingCommand(owner, null, "seed:" + owner, "Test funds",
				List.of(new LedgerEntryPosting(walletId, null, LedgerBucket.AVAILABLE,
						new BigDecimal("11.00"), LedgerEntryType.TOP_UP))));
		assertTrue(wallet.hold(new HoldFundsCommand(owner, payment, Money.of(new BigDecimal("11.00")),
				payment + ":hold")).held());
		return new Prepared(owner, payment);
	}

	private CaptureFundsCommand capture(UUID payment) {
		return new CaptureFundsCommand(payment, payment + ":capture", Money.of(new BigDecimal("10.00")),
				Money.of(new BigDecimal("1.00")), null, Money.of(BigDecimal.ZERO));
	}

	private record Prepared(UUID owner, UUID payment) { }
}
