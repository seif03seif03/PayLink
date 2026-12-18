package com.paylink.wallet;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.when;

import java.math.BigDecimal;
import java.time.Instant;
import java.util.List;
import java.util.Map;
import java.util.UUID;

import com.paylink.contracts.account.AccountPort;
import com.paylink.contracts.account.AccountSnapshot;
import com.paylink.contracts.account.AccountStatus;
import com.paylink.contracts.account.AccountType;
import com.paylink.contracts.account.VerificationLevel;
import com.paylink.contracts.biller.BillerGatewayPort;
import com.paylink.contracts.biller.ProviderOutcome;
import com.paylink.contracts.biller.ProviderOutcomeType;
import com.paylink.contracts.catalog.BillerCatalogPort;
import com.paylink.contracts.catalog.BillerServiceDefinition;
import com.paylink.contracts.common.Money;
import com.paylink.contracts.fraud.FraudCheckPort;
import com.paylink.contracts.fraud.FraudDecision;
import com.paylink.contracts.ledger.LedgerBucket;
import com.paylink.contracts.ledger.LedgerEntryPosting;
import com.paylink.contracts.ledger.LedgerEntryType;
import com.paylink.contracts.ledger.LedgerPort;
import com.paylink.contracts.ledger.LedgerPostingCommand;
import com.paylink.contracts.payment.DailyPaymentLimitPort;
import com.paylink.contracts.payment.PaymentStatus;
import com.paylink.contracts.payment.QuotePort;
import com.paylink.contracts.payment.QuoteSnapshot;
import com.paylink.payment.application.PaymentExecutionService;
import com.paylink.payment.application.PaymentInitiationCommand;
import com.paylink.payment.application.PaymentInitiationService;
import com.paylink.payment.application.PaymentLimitDecision;
import com.paylink.payment.application.PaymentLimitService;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.test.context.bean.override.mockito.MockitoBean;

@SpringBootTest(properties = {
    "spring.datasource.url=jdbc:h2:mem:real-wallet-flow;MODE=PostgreSQL;DB_CLOSE_DELAY=-1",
    "spring.sql.init.schema-locations=classpath:db/migration/V413__payment_execution.sql,classpath:db/migration/V415__payment_notification_recovery.sql,classpath:db/migration/V416__payment_processing.sql"
})
class PaymentWalletFlowIntegrationTests {
	@Autowired PaymentInitiationService initiation;
	@Autowired PaymentExecutionService execution;
	@Autowired QuotePort quotes;
	@Autowired PaymentWalletAdapter wallet;
	@Autowired WalletProvisioningAdapter provisioner;
	@Autowired LedgerPort ledger;
	@Autowired JdbcTemplate db;
	@MockitoBean AccountPort accounts;
	@MockitoBean FraudCheckPort fraud;
	@MockitoBean PaymentLimitService limits;
	@MockitoBean DailyPaymentLimitPort dailyLimits;
	@MockitoBean BillerCatalogPort catalog;
	@MockitoBean BillerGatewayPort gateway;

	private final UUID customer = UUID.randomUUID();
	private final UUID agent = UUID.randomUUID();
	private final UUID service = UUID.randomUUID();

	@BeforeEach
	void setup() {
		db.execute("CREATE TABLE IF NOT EXISTS wallet (wallet_id UUID PRIMARY KEY, owner_user_id UUID UNIQUE, "
				+ "wallet_type VARCHAR(20) NOT NULL, currency CHAR(3) NOT NULL, wallet_code VARCHAR(40) UNIQUE, "
				+ "created_at TIMESTAMP WITH TIME ZONE NOT NULL)");
		db.execute("ALTER TABLE payment_wallet_operation DROP CONSTRAINT IF EXISTS fk_wallet_operation_payment");
		db.execute("ALTER TABLE payment_wallet_operation ADD CONSTRAINT fk_wallet_operation_payment "
				+ "FOREIGN KEY (payment_id) REFERENCES wallet_payment_reference(payment_id)");
		when(accounts.findRequired(any())).thenAnswer(invocation -> {
			UUID id = invocation.getArgument(0);
			return new AccountSnapshot(id, id.equals(agent) ? AccountType.AGENT : AccountType.CUSTOMER,
					AccountStatus.ACTIVE, VerificationLevel.BASIC, null);
		});
		when(fraud.checkNewAttempt(any())).thenReturn(FraudDecision.allow());
		when(limits.checkAndReserve(any())).thenReturn(PaymentLimitDecision.allow());
		when(catalog.findActiveService("ElectroCo", "electric"))
				.thenReturn(new BillerServiceDefinition(service, "ElectroCo", "electric", true, null, null, List.of()));
		provisioner.openWallet(customer);
		provisioner.openWallet(agent);
	}

	@Test
	void agentPaymentHoldsAndCapturesTheAgentWallet() {
		seed(agent, "100.00");
		var command = command(agent);
		var result = initiation.initiate(command);
		assertEquals(PaymentStatus.FUNDS_HELD, result.status());
		assertEquals(new BigDecimal("89.00"), wallet.balanceOf(agent).available().amount());
		assertEquals(new BigDecimal("11.00"), wallet.balanceOf(agent).held().amount());
		assertEquals(new BigDecimal("0.00"), wallet.balanceOf(customer).available().amount());
		when(gateway.submit(any())).thenReturn(new ProviderOutcome(ProviderOutcomeType.COMPLETED, "confirmed", null));
		execution.process(result.paymentReference());
		assertEquals(new BigDecimal("0.00"), wallet.balanceOf(agent).held().amount());
		assertEquals(new BigDecimal("89.40"), wallet.balanceOf(agent).available().amount());
		assertEquals(result, initiation.initiate(command));
	}

	@Test
	void customerPaymentReleasesHeldFundsAfterBillerFailure() {
		seed(customer, "100.00");
		var result = initiation.initiate(command(null));
		assertEquals(new BigDecimal("11.00"), wallet.balanceOf(customer).held().amount());
		when(gateway.submit(any())).thenReturn(new ProviderOutcome(ProviderOutcomeType.FAILED, null, "refused"));
		execution.process(result.paymentReference());
		assertEquals(new BigDecimal("100.00"), wallet.balanceOf(customer).available().amount());
		assertEquals(new BigDecimal("0.00"), wallet.balanceOf(customer).held().amount());
	}

	private void seed(UUID owner, String amount) {
		UUID walletId = db.queryForObject("select wallet_id from wallet where owner_user_id=?", UUID.class, owner);
		ledger.post(new LedgerPostingCommand(owner, null, "seed:" + UUID.randomUUID(), "Test funds",
				List.of(new LedgerEntryPosting(walletId, null, LedgerBucket.AVAILABLE,
						new BigDecimal(amount), LedgerEntryType.TOP_UP))));
	}

	private PaymentInitiationCommand command(UUID agentId) {
		var command = new PaymentInitiationCommand(customer, agentId, UUID.randomUUID(), "ElectroCo", "electric",
				Map.of("meter", "123"), UUID.randomUUID().toString());
		Instant now = Instant.now();
		quotes.save(new QuoteSnapshot(command.quoteId(), customer, agentId, service, command.billerCode(),
				command.serviceCode(), command.customerInputFingerprint(), Money.of(new BigDecimal("10.00")),
				Money.of(new BigDecimal("1.00")), Money.of(new BigDecimal("11.00")), "rule", now,
				now.plusSeconds(300), "provider-reference"));
		return command;
	}
}
