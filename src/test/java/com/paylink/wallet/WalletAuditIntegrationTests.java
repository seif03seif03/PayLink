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
	@Autowired private JdbcTemplate jdbc;
	@Autowired private AuditRecordFinder finder;
	@MockitoSpyBean private AuditRecordWriter audit;

	@Test
	void holdAndReplayWriteExactlyOneAuditRecordPerLedgerEntry() {
		var ids = seed();
		var hold = new HoldFundsCommand(ids.owner(), ids.payment(), Money.of(new BigDecimal("11.00")),
				"hold:" + ids.payment());
		wallet.hold(hold);
		wallet.hold(hold);
		var entries = finder.find(new AuditRecordQuery(null, null, null, ids.payment()));
		assertEquals(2, entries.size());
		assertEquals(2, entries.stream().filter(e -> "WALLET_LEDGER_ENTRY".equals(e.action())).count());
		assertEquals(2, entries.stream().filter(e -> ids.owner().equals(e.actorAccountId())).count());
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
		jdbc.update("insert into payment_wallet(owner_id) values (?)", owner.toString());
		jdbc.update("insert into payment_record(payment_id,payment_reference,owner_id,service_id,biller_code,"
				+ "biller_reference,bill_amount,fee_amount,total_amount,status,created_at,updated_at) "
				+ "values (?,?,?,?,?,?,?,?,?,'INITIATED',current_timestamp,current_timestamp)",
				payment, reference, owner.toString(), UUID.randomUUID(), "ELECTROCO", "bill", 10, 1, 11);
		jdbc.update("insert into payment_ledger_entry(entry_id,owner_id,bucket,amount,created_at) "
				+ "values (?,?,'AVAILABLE',100,current_timestamp)", UUID.randomUUID(), owner.toString());
		return new Ids(owner, payment);
	}

	private record Ids(UUID owner, UUID payment) {
	}
}
