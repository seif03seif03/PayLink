package com.paylink.wallet;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.doThrow;

import java.math.BigDecimal;
import java.util.UUID;

import com.paylink.PaylinkTestPorts;
import com.paylink.audit.application.AuditRecordFinder;
import com.paylink.audit.application.AuditRecordQuery;
import com.paylink.audit.application.AuditRecordWriter;
import com.paylink.contracts.common.Money;
import com.paylink.contracts.ledger.LedgerBucket;
import com.paylink.contracts.ledger.LedgerEntryPosting;
import com.paylink.contracts.ledger.LedgerEntryType;
import com.paylink.contracts.ledger.LedgerPort;
import com.paylink.contracts.ledger.LedgerPostingCommand;
import java.util.List;
import com.paylink.contracts.wallet.HoldFundsCommand;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.context.annotation.Import;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.test.context.bean.override.mockito.MockitoSpyBean;

@SpringBootTest(properties = {
		"spring.datasource.url=${wallet.audit.test.url:jdbc:h2:mem:wallet-audit;MODE=PostgreSQL;DB_CLOSE_DELAY=-1}",
		"spring.sql.init.schema-locations=classpath:db/migration/V413__payment_execution.sql,classpath:db/migration/V415__payment_notification_recovery.sql,classpath:db/migration/V416__payment_processing.sql"
})
@Import(PaylinkTestPorts.class)
class WalletAuditIntegrationTests {
	@Autowired private PaymentWalletAdapter wallet;
	@Autowired private WalletProvisioningAdapter provisioning;
	@Autowired private LedgerPort ledger;
	@Autowired private JdbcTemplate jdbc;
	@Autowired private AuditRecordFinder finder;
	@MockitoSpyBean private AuditRecordWriter audit;

	@Test
	void holdAndReplayWriteOneAuditRecordForTheLedgerOperation() {
		var ids = seed();
		var hold = new HoldFundsCommand(ids.owner(), ids.payment(), Money.of(new BigDecimal("11.00")),
				"hold:" + ids.payment());
		wallet.hold(hold);
		wallet.hold(hold);
		var entries = finder.find(new AuditRecordQuery(null, null, null, ids.payment()));
		assertEquals(1, entries.size());
		assertEquals("LEDGER_POSTED", entries.getFirst().action());
		assertEquals(ids.owner(), entries.getFirst().actorAccountId());
		assertEquals(2, jdbc.queryForObject("select count(*) from ledger_entry where operation_id=?",
				Integer.class, hold.operationId()));
	}

	@Test
	void auditFailureRollsBackTheHoldAndItsLedgerWrites() {
		var ids = seed();
		var hold = new HoldFundsCommand(ids.owner(), ids.payment(), Money.of(new BigDecimal("11.00")),
				"hold:" + ids.payment());
		doThrow(new IllegalStateException("audit unavailable")).when(audit).record(any());
		assertThrows(org.springframework.dao.InvalidDataAccessApiUsageException.class, () -> wallet.hold(hold));
		assertEquals(new BigDecimal("100.00"), wallet.balanceOf(ids.owner()).available().amount());
		assertEquals(new BigDecimal("0.00"), wallet.balanceOf(ids.owner()).held().amount());
		assertEquals(0, jdbc.queryForObject("select count(*) from payment_wallet_operation where operation_id=?",
				Integer.class, hold.operationId()));
	}

	private Ids seed() {
		UUID owner = UUID.randomUUID();
		UUID payment = UUID.randomUUID();
		String reference = "PL-" + payment;
		jdbc.execute("CREATE TABLE IF NOT EXISTS wallet (wallet_id UUID PRIMARY KEY, owner_user_id UUID UNIQUE, "
				+ "wallet_type VARCHAR(20) NOT NULL, currency CHAR(3) NOT NULL, wallet_code VARCHAR(40) UNIQUE, "
				+ "created_at TIMESTAMP WITH TIME ZONE NOT NULL)");
		provisioning.openWallet(owner);
		UUID walletId = jdbc.queryForObject("select wallet_id from wallet where owner_user_id=?", UUID.class, owner);
		jdbc.update("insert into payment_record(payment_id,payment_reference,owner_id,service_id,biller_code,"
				+ "biller_reference,bill_amount,fee_amount,total_amount,status,created_at,updated_at) "
				+ "values (?,?,?,?,?,?,?,?,?,'INITIATED',current_timestamp,current_timestamp)",
				payment, reference, owner.toString(), UUID.randomUUID(), "ELECTROCO", "bill", 10, 1, 11);
		ledger.post(new LedgerPostingCommand(owner, null, "seed:" + owner, "Test initial balance",
				List.of(new LedgerEntryPosting(walletId, null, LedgerBucket.AVAILABLE,
						new BigDecimal("100.00"), LedgerEntryType.TOP_UP))));
		return new Ids(owner, payment);
	}

	private record Ids(UUID owner, UUID payment) {
	}
}
