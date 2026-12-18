package com.paylink.payment.application;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import java.math.BigDecimal;
import java.time.Instant;
import java.util.List;
import java.util.Map;
import java.util.UUID;

import com.paylink.PaylinkTestPorts;
import com.paylink.biller.integration.BillerGateway;
import com.paylink.biller.integration.BillerGatewayFactory;
import com.paylink.biller.integration.PaymentSubmission;
import com.paylink.biller.integration.ProviderOutcome;
import com.paylink.biller.integration.ProviderOutcomeType;
import com.paylink.contracts.catalog.BillerCatalogPort;
import com.paylink.contracts.catalog.BillerServiceDefinition;
import com.paylink.contracts.common.Money;
import com.paylink.contracts.fee.PaymentLimitRule;
import com.paylink.contracts.fee.PaymentLimitRulePort;
import com.paylink.contracts.payment.PaymentStatus;
import com.paylink.contracts.payment.QuotePort;
import com.paylink.contracts.payment.QuoteSnapshot;
import com.paylink.contracts.wallet.AgentCashTransferPort;
import com.paylink.contracts.wallet.HoldResult;
import com.paylink.contracts.wallet.WalletPort;
import com.paylink.contracts.wallet.WalletTopUpPort;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.context.annotation.Import;
import org.springframework.test.context.bean.override.mockito.MockitoBean;

@SpringBootTest(properties = {
		"spring.datasource.url=jdbc:h2:mem:biller-e2e;MODE=PostgreSQL;DB_CLOSE_DELAY=-1",
		"spring.sql.init.schema-locations=classpath:db/migration/V413__payment_execution.sql,classpath:db/migration/V415__payment_notification_recovery.sql,classpath:db/migration/V416__payment_processing.sql"
})
@Import(PaylinkTestPorts.class)
class PaymentBillerEndToEndTests {
	@Autowired private PaymentInitiationService initiation;
	@Autowired private PaymentExecutionService execution;
	@Autowired private QuotePort quotes;
	@Autowired private PaymentQueryService queries;
	@Autowired private com.paylink.audit.application.AuditRecordFinder auditFinder;
	@Autowired private com.paylink.biller.integration.resolution.PaymentResolutionRouter router;
	@MockitoBean private BillerCatalogPort catalog;
	@MockitoBean private PaymentLimitRulePort limits;
	@MockitoBean private BillerGatewayFactory gateways;
	@MockitoBean(extraInterfaces = {AgentCashTransferPort.class, WalletTopUpPort.class})
	private WalletPort wallet;

	@Test
	void storedInquiryReferenceReachesProviderAndCompletionCapturesHold() {
		var account = UUID.randomUUID();
		var service = UUID.randomUUID();
		var quoteId = UUID.randomUUID();
		var now = Instant.now();
		var inputs = Map.of("meter", "123");
		var bill = Money.of(new BigDecimal("10.00"));
		var fee = Money.of(new BigDecimal("1.00"));
		var total = Money.of(new BigDecimal("11.00"));
		var command = new PaymentInitiationCommand(account, null, quoteId, "ELECTROCO", "POWER", inputs, "key");
		quotes.save(new QuoteSnapshot(quoteId, account, null, service, "ELECTROCO", "POWER",
				command.customerInputFingerprint(), bill, fee, total, "rule", now, now.plusSeconds(300), "provider-ref"));
		when(catalog.findActiveService("ELECTROCO", "POWER"))
				.thenReturn(new BillerServiceDefinition(service, "ELECTROCO", "POWER", true, bill, total, List.of()));
		when(limits.findRequired(any(), any())).thenReturn(new PaymentLimitRule(total, bill, total));
		when(wallet.hold(any())).thenReturn(new HoldResult(UUID.randomUUID(), true, null));
		var provider = org.mockito.Mockito.mock(BillerGateway.class);
		when(gateways.forBiller("ELECTROCO")).thenReturn(provider);
		var result = initiation.initiate(command);
		when(provider.submit(any())).thenReturn(new ProviderOutcome(ProviderOutcomeType.UNKNOWN,
				result.paymentReference(), "provider-receipt", "event", "paid"));
		execution.process(result.paymentReference());
		verify(provider).submit(new PaymentSubmission("ELECTROCO", result.paymentReference(),
				"provider-ref", new BigDecimal("10.00"), inputs));
		assertEquals(PaymentStatus.UNKNOWN, queries.findByReference(result.paymentReference()).orElseThrow().status());
		router.resolve(new com.paylink.biller.integration.resolution.PaymentResolution("callback-" + result.paymentId(),
				result.paymentReference(), ProviderOutcomeType.COMPLETED, new BigDecimal("10.00"),
				com.paylink.biller.integration.resolution.ResolutionSource.CALLBACK, "paid"));
		verify(wallet).capture(any());
		assertEquals(PaymentStatus.COMPLETED, queries.findByReference(result.paymentReference()).orElseThrow().status());
		var audit = auditFinder.find(new com.paylink.audit.application.AuditRecordQuery(null, null, null, result.paymentId()));
		assertEquals(4, audit.stream().filter(entry -> entry.action().equals("PAYMENT_STATUS_CHANGED")).count());
	}
}
