package com.paylink.payment.application;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.when;
import static org.mockito.Mockito.doThrow;

import com.paylink.biller.integration.callback.TopUpNetCallbackRequest;
import com.paylink.biller.integration.callback.TopUpNetCallbackService;
import com.paylink.biller.reconciliation.ReconciliationService;
import com.paylink.contracts.notification.NotificationChannel;
import com.paylink.contracts.notification.NotificationDeliveryPort;
import com.paylink.notification.application.NotificationDeliveryStatus;
import com.paylink.notification.application.NotificationStore;
import com.paylink.notification.application.StoredNotification;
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
import com.paylink.contracts.payment.PaymentResolution;
import com.paylink.contracts.payment.ResolutionSource;
import com.paylink.contracts.biller.ProviderOutcomeType;
import com.paylink.contracts.payment.QuotePort;
import com.paylink.contracts.payment.QuoteSnapshot;
import com.paylink.contracts.wallet.WalletProvisioningPort;
import com.paylink.contracts.wallet.WalletQueryPort;
import com.sun.net.httpserver.HttpServer;
import java.io.IOException;
import java.math.BigDecimal;
import java.net.InetSocketAddress;
import java.nio.charset.StandardCharsets;
import java.time.Instant;
import java.time.LocalDate;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.Executors;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicInteger;
import java.util.concurrent.atomic.AtomicReference;
import org.junit.jupiter.api.AfterAll;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.condition.EnabledIfEnvironmentVariable;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.test.context.TestConfiguration;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Import;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.test.context.DynamicPropertyRegistry;
import org.springframework.test.context.DynamicPropertySource;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.transaction.PlatformTransactionManager;
import org.springframework.transaction.support.TransactionTemplate;
import com.paylink.payment.infrastructure.PaymentExecutionStore;

/** PostgreSQL financial scenarios using the real wallet, ledger and HTTP biller adapter. */
@EnabledIfEnvironmentVariable(named = "PAYLINK_HARD_CASES_DB_URL", matches = ".+")
@Import(PostgresFinancialHardCasesTests.NewBillerConfiguration.class)
@SpringBootTest(properties = {
		"spring.flyway.enabled=true", "spring.jpa.hibernate.ddl-auto=none", "spring.sql.init.mode=never",
		"paylink.execution.enabled=false", "paylink.notifications.poll-delay=PT24H"
})
class PostgresFinancialHardCasesTests {
	private static HttpServer server;
	private static final AtomicReference<String> STATUS = new AtomicReference<>("COMPLETED");
	private static final AtomicInteger REQUESTS = new AtomicInteger();
	private static final AtomicInteger DELAY_SECONDS = new AtomicInteger();
	private final UUID account = UUID.randomUUID();
	private final UUID service = UUID.randomUUID();

	@Autowired PaymentInitiationService initiation;
	@Autowired PaymentExecutionService execution;
	@Autowired PaymentExecutionStore executionStore;
	@Autowired PlatformTransactionManager transactionManager;
	@Autowired PaymentQueryService queries;
	@Autowired QuotePort quotes;
	@Autowired WalletProvisioningPort provisioning;
	@Autowired WalletQueryPort wallets;
	@Autowired LedgerPort ledger;
	@Autowired JdbcTemplate db;
	@Autowired NotificationStore notifications;
	@Autowired TopUpNetCallbackService callbacks;
	@Autowired ReconciliationService reconciliation;
	@MockitoBean(name = "smsDeliveryAdapter") NotificationDeliveryPort sms;
	@MockitoBean BillerCatalogPort catalog;
	@MockitoBean FraudCheckPort fraud;
	@MockitoBean PaymentLimitService limits;
	@MockitoBean DailyPaymentLimitPort dailyLimits;

	@DynamicPropertySource
	static void properties(DynamicPropertyRegistry properties) throws IOException {
		server = HttpServer.create(new InetSocketAddress("127.0.0.1", 0), 0);
		server.createContext("/v1/payments", exchange -> {
			REQUESTS.incrementAndGet();
			try {
				TimeUnit.SECONDS.sleep(DELAY_SECONDS.get());
				byte[] body = ("{\"status\":\"" + STATUS.get()
						+ "\",\"billerReference\":\"provider-ref\",\"message\":\"mock result\"}")
						.getBytes(StandardCharsets.UTF_8);
				exchange.getResponseHeaders().set("Content-Type", "application/json");
				exchange.sendResponseHeaders(200, body.length);
				try (var stream = exchange.getResponseBody()) { stream.write(body); }
			} catch (InterruptedException exception) {
				Thread.currentThread().interrupt();
			} catch (IOException ignored) {
				// The payment worker may have timed out and closed its connection.
			} finally {
				exchange.close();
			}
		});
		server.createContext("/soap", exchange -> {
			REQUESTS.incrementAndGet();
			byte[] body = "<Response><Status>REFUSED</Status><BillerReference>provider-ref</BillerReference>"
					.concat("<Message>AquaCo refused the payment</Message></Response>")
					.getBytes(StandardCharsets.UTF_8);
			exchange.getResponseHeaders().set("Content-Type", "text/xml");
			exchange.sendResponseHeaders(200, body.length);
			try (var stream = exchange.getResponseBody()) { stream.write(body); }
		});
		server.createContext("/payments", exchange -> {
			REQUESTS.incrementAndGet();
			byte[] body = "{\"status\":\"ACCEPTED\",\"billerReference\":\"provider-ref\"}"
					.getBytes(StandardCharsets.UTF_8);
			exchange.getResponseHeaders().set("Content-Type", "application/json");
			exchange.sendResponseHeaders(200, body.length);
			try (var stream = exchange.getResponseBody()) { stream.write(body); }
		});
		server.start();
		properties.add("spring.datasource.url", () -> System.getenv("PAYLINK_HARD_CASES_DB_URL"));
		properties.add("spring.datasource.username", () -> System.getenv("PAYLINK_HARD_CASES_DB_USER"));
		properties.add("spring.datasource.password", () -> System.getenv("PAYLINK_HARD_CASES_DB_PASSWORD"));
		properties.add("paylink.billers.electroco.base-url", () -> "http://127.0.0.1:" + server.getAddress().getPort());
		properties.add("paylink.billers.electroco.api-token", () -> "local-test-token");
		properties.add("paylink.billers.aquaco.base-url", () -> "http://127.0.0.1:" + server.getAddress().getPort());
		properties.add("paylink.billers.aquaco.api-token", () -> "local-test-token");
		properties.add("paylink.billers.topupnet.base-url", () -> "http://127.0.0.1:" + server.getAddress().getPort());
		properties.add("paylink.billers.topupnet.api-token", () -> "local-test-token");
		properties.add("paylink.billers.topupnet.callback-secret", () -> "hard-case-callback-secret");
	}

	@AfterAll
	static void stopServer() {
		if (server != null) { server.stop(0); }
	}

	@BeforeEach
	void setup() {
		STATUS.set("COMPLETED");
		REQUESTS.set(0);
		DELAY_SECONDS.set(0);
		db.update("""
				insert into user_account (user_id,phone,display_name,password_hash,account_type,
				verification_level,account_status,created_at)
				values (?,?, 'Test customer','test','CUSTOMER','BASIC','ACTIVE',current_timestamp)
				""", account, "pg-" + account.toString().substring(0, 27));
		provisioning.openWallet(account);
		when(fraud.checkNewAttempt(any())).thenReturn(FraudDecision.allow());
		when(limits.checkAndReserve(any())).thenReturn(PaymentLimitDecision.allow());
		when(catalog.findActiveService("ELECTROCO", "POWER"))
				.thenReturn(new BillerServiceDefinition(service, "ELECTROCO", "POWER", true, null, null, List.of()));
		when(catalog.findActiveService("AQUACO", "POWER"))
				.thenReturn(new BillerServiceDefinition(service, "AQUACO", "POWER", true, null, null, List.of()));
		when(catalog.findActiveService("TOPUPNET", "POWER"))
				.thenReturn(new BillerServiceDefinition(service, "TOPUPNET", "POWER", true, null, null, List.of()));
		when(catalog.findActiveService("NEWCO", "POWER"))
				.thenReturn(new BillerServiceDefinition(service, "NEWCO", "POWER", true, null, null, List.of()));
	}

	@Test
	void interruptedClaimKeepsRealHoldAndLateEvidenceCapturesOnce() {
		seed("11.00");
		var result = initiation.initiate(command());
		new TransactionTemplate(transactionManager).executeWithoutResult(tx -> {
			executionStore.lock(result.paymentReference());
			executionStore.transition(result.paymentId(), PaymentStatus.FUNDS_HELD,
					PaymentStatus.SENT_TO_BILLER, "Submission claimed");
			executionStore.schedule(result.paymentId(), Instant.now().minusSeconds(1));
		});
		execution.process(result.paymentReference());
		assertEquals(PaymentStatus.UNKNOWN, queries.findById(result.paymentId()).orElseThrow().status());
		assertEquals(new BigDecimal("11.00"), wallets.balanceOf(account).held().amount());
		assertEquals(0, REQUESTS.get());
		var evidence = new PaymentResolution(result.paymentReference(), "recovery:" + result.paymentId(),
				ResolutionSource.RECONCILIATION, ProviderOutcomeType.COMPLETED, "provider-ref", null, Instant.now());
		execution.resolve(evidence);
		execution.resolve(evidence);
		assertEquals(PaymentStatus.COMPLETED, queries.findById(result.paymentId()).orElseThrow().status());
		assertEquals(new BigDecimal("0.00"), wallets.balanceOf(account).held().amount());
		assertEquals(1, db.queryForObject("select count(*) from ledger_entry where payment_id=? "
				+ "and entry_type='CAPTURE'", Integer.class, result.paymentId()));
		assertEquals(0, REQUESTS.get());
	}

	@Test
	void duplicateRequestMakesOneRealHoldAndOneBillerSubmission() throws Exception {
		seed("11.00");
		var command = command();
		try (var pool = Executors.newFixedThreadPool(2)) {
			var start = new CountDownLatch(1);
			var first = pool.submit(() -> { start.await(); return initiation.initiate(command); });
			var second = pool.submit(() -> { start.await(); return initiation.initiate(command); });
			start.countDown();
			var result = first.get(20, TimeUnit.SECONDS);
			assertEquals(result, second.get(20, TimeUnit.SECONDS));
			execution.process(result.paymentReference());
			execution.process(result.paymentReference());
			assertEquals(1, REQUESTS.get());
			assertEquals(PaymentStatus.COMPLETED, queries.findById(result.paymentId()).orElseThrow().status());
			assertEquals(new BigDecimal("0.00"), wallets.balanceOf(account).available().amount());
			assertEquals(new BigDecimal("0.00"), wallets.balanceOf(account).held().amount());
			assertEquals(2, db.queryForObject("select count(*) from ledger_entry where payment_id=? and entry_type='HOLD'",
					Integer.class, result.paymentId()));
		}
	}

	@Test
	void concurrentDistinctPaymentsCannotOverdrawTheRealWallet() throws Exception {
		seed("11.00");
		var firstCommand = command();
		var secondCommand = command();
		try (var pool = Executors.newFixedThreadPool(2)) {
			var start = new CountDownLatch(1);
			var first = pool.submit(() -> { start.await(); return initiation.initiate(firstCommand); });
			var second = pool.submit(() -> { start.await(); return initiation.initiate(secondCommand); });
			start.countDown();
			var outcomes = List.of(first.get(20, TimeUnit.SECONDS).status(), second.get(20, TimeUnit.SECONDS).status());
			assertEquals(1, outcomes.stream().filter(PaymentStatus.FUNDS_HELD::equals).count());
			assertEquals(1, outcomes.stream().filter(PaymentStatus.REJECTED::equals).count());
			assertEquals(new BigDecimal("0.00"), wallets.balanceOf(account).available().amount());
			assertEquals(new BigDecimal("11.00"), wallets.balanceOf(account).held().amount());
		}
	}

	@Test
	void slowBillerLeavesRealFundsHeldAndPaymentUnknown() {
		seed("11.00");
		DELAY_SECONDS.set(12);
		var result = initiation.initiate(command());
		execution.process(result.paymentReference());
		assertEquals(PaymentStatus.UNKNOWN, queries.findById(result.paymentId()).orElseThrow().status());
		assertEquals(new BigDecimal("0.00"), wallets.balanceOf(account).available().amount());
		assertEquals(new BigDecimal("11.00"), wallets.balanceOf(account).held().amount());
		assertTrue(REQUESTS.get() > 0);
	}

	@Test
	void aquaRefusalReleasesFundsNotifiesCustomerAndCreatesReconciliationDifference() throws Exception {
		seed("11.00");
		var result = initiation.initiate(command("AQUACO"));
		execution.process(result.paymentReference());
		assertEquals(PaymentStatus.REFUNDED, queries.findById(result.paymentId()).orElseThrow().status());
		assertEquals(new BigDecimal("11.00"), wallets.balanceOf(account).available().amount());
		assertEquals(new BigDecimal("0.00"), wallets.balanceOf(account).held().amount());
		var message = awaitSms(result.paymentId());
		assertTrue(message.message().contains("AquaCo refused the payment"));
		var file = "payment_reference,biller_reference,amount,status\n"
				+ result.paymentReference() + ",provider-ref,10.00,SETTLED\n";
		var report = reconciliation.reconcile("AQUACO", LocalDate.now(), "settlement.csv", file);
		assertEquals(1, report.supportReviewCount());
		assertEquals("SUPPORT_REVIEW", report.lines().getFirst().result());
	}

	@Test
	void smsOutageDoesNotUndoPaymentAndRetriesBecomeUndelivered() throws Exception {
		seed("11.00");
		doThrow(new IllegalStateException("SMS unavailable")).when(sms).deliver(any());
		var result = initiation.initiate(command());
		execution.process(result.paymentReference());
		var message = awaitSms(result.paymentId());
		for (int minute = 1; minute <= 5; minute++) {
			notifications.tryDeliver(message.notificationId(), Instant.now().plusSeconds(60L * minute), row -> {
				throw new IllegalStateException("SMS unavailable");
			});
		}
		var finalMessage = notifications.findByPaymentId(result.paymentId()).stream()
				.filter(row -> row.channel() == NotificationChannel.SMS).findFirst().orElseThrow();
		assertEquals(NotificationDeliveryStatus.UNDELIVERED, finalMessage.status());
		assertEquals(4, finalMessage.attempts().size());
		assertEquals(PaymentStatus.COMPLETED, queries.findById(result.paymentId()).orElseThrow().status());
		assertEquals(new BigDecimal("0.00"), wallets.balanceOf(account).held().amount());
	}

	@Test
	void duplicateAuthenticatedTopUpNetCallbackCapturesOnlyOnce() throws Exception {
		seed("11.00");
		var result = initiation.initiate(command("TOPUPNET"));
		execution.process(result.paymentReference());
		var callback = new TopUpNetCallbackRequest("event-" + UUID.randomUUID(), result.paymentReference(),
				"SUCCESS", new BigDecimal("10.00"), "confirmed", Instant.now().toEpochMilli());
		var canonical = callback.eventId() + "\n" + callback.paymentReference() + "\n" + callback.status()
				+ "\n" + callback.amount().setScale(2).toPlainString() + "\n" + callback.timestamp();
		var mac = javax.crypto.Mac.getInstance("HmacSHA256");
		mac.init(new javax.crypto.spec.SecretKeySpec("hard-case-callback-secret".getBytes(StandardCharsets.UTF_8),
				"HmacSHA256"));
		String signature = java.util.HexFormat.of().formatHex(mac.doFinal(canonical.getBytes(StandardCharsets.UTF_8)));
		assertTrue(!callbacks.accept(callback, signature).duplicate());
		assertTrue(callbacks.accept(callback, signature).duplicate());
		assertEquals(PaymentStatus.COMPLETED, queries.findById(result.paymentId()).orElseThrow().status());
		assertEquals(1, db.queryForObject("select count(*) from ledger_entry where payment_id=? and entry_type='CAPTURE'",
				Integer.class, result.paymentId()));
		assertEquals(new BigDecimal("0.00"), wallets.balanceOf(account).held().amount());
	}

	@Test
	void addingAnotherBillerAdapterDoesNotChangePaymentOrWalletLogic() {
		seed("11.00");
		var result = initiation.initiate(command("NEWCO"));
		execution.process(result.paymentReference());
		assertEquals(PaymentStatus.COMPLETED, queries.findById(result.paymentId()).orElseThrow().status());
		assertEquals(new BigDecimal("0.00"), wallets.balanceOf(account).available().amount());
		assertEquals(new BigDecimal("0.00"), wallets.balanceOf(account).held().amount());
	}

	@TestConfiguration(proxyBeanMethods = false)
	static class NewBillerConfiguration {
		@Bean
		com.paylink.biller.integration.BillerGatewayAdapter newBillerAdapter() {
			return new com.paylink.biller.integration.BillerGatewayAdapter() {
				@Override
				public java.util.Set<String> billerCodes() { return java.util.Set.of("NEWCO"); }
				@Override
				public com.paylink.biller.integration.InquiryResult inquire(
						com.paylink.biller.integration.InquiryRequest request) {
					return new com.paylink.biller.integration.InquiryResult("provider-ref", "test",
							new BigDecimal("10.00"), "EGP", null);
				}
				@Override
				public com.paylink.biller.integration.ProviderOutcome submit(
						com.paylink.biller.integration.PaymentSubmission submission) {
					return new com.paylink.biller.integration.ProviderOutcome(
							com.paylink.biller.integration.ProviderOutcomeType.COMPLETED,
							submission.paymentReference(), submission.billerReference(), null, "confirmed");
				}
				@Override
				public com.paylink.biller.integration.ProviderOutcome queryStatus(String reference) {
					return new com.paylink.biller.integration.ProviderOutcome(
							com.paylink.biller.integration.ProviderOutcomeType.COMPLETED,
							reference, "provider-ref", null, "confirmed");
				}
			};
		}
	}

	private StoredNotification awaitSms(UUID paymentId) throws InterruptedException {
		for (int i = 0; i < 100; i++) {
			var smsMessage = notifications.findByPaymentId(paymentId).stream()
					.filter(row -> row.channel() == NotificationChannel.SMS && !row.attempts().isEmpty()).findFirst();
			if (smsMessage.isPresent()) { return smsMessage.get(); }
			Thread.sleep(50);
		}
		throw new AssertionError("SMS notification was not attempted");
	}

	private void seed(String amount) {
		UUID walletId = wallets.balanceOf(account).walletId();
		ledger.post(new LedgerPostingCommand(account, null, "seed:" + UUID.randomUUID(), "Test funds",
				List.of(new LedgerEntryPosting(walletId, null, LedgerBucket.AVAILABLE,
						new BigDecimal(amount), LedgerEntryType.TOP_UP))));
	}

	private PaymentInitiationCommand command() {
		return command("ELECTROCO");
	}

	private PaymentInitiationCommand command(String biller) {
		var command = new PaymentInitiationCommand(account, null, UUID.randomUUID(), biller, "POWER",
				Map.of("meter", "123"), UUID.randomUUID().toString());
		Instant now = Instant.now();
		quotes.save(new QuoteSnapshot(command.quoteId(), account, null, service, command.billerCode(),
				command.serviceCode(), command.customerInputFingerprint(), Money.of(new BigDecimal("10.00")),
				Money.of(new BigDecimal("1.00")), Money.of(new BigDecimal("11.00")), "rule", now,
				now.plusSeconds(300), "provider-ref"));
		return command;
	}
}
