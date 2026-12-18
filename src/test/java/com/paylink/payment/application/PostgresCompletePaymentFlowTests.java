package com.paylink.payment.application;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import com.paylink.account.application.AccountRegistrationService;
import com.paylink.account.application.RegisterCustomerCommand;
import com.paylink.catalog.application.CatalogNotFoundException;
import com.paylink.contracts.common.Money;
import com.paylink.contracts.payment.PaymentStatus;
import com.paylink.contracts.wallet.WalletQueryPort;
import com.paylink.contracts.wallet.WalletTopUpPort;
import com.sun.net.httpserver.HttpServer;
import java.io.IOException;
import java.math.BigDecimal;
import java.net.InetSocketAddress;
import java.nio.charset.StandardCharsets;
import java.util.Map;
import java.util.UUID;
import java.util.concurrent.atomic.AtomicInteger;
import org.junit.jupiter.api.AfterAll;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.condition.EnabledIfEnvironmentVariable;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.test.context.DynamicPropertyRegistry;
import org.springframework.test.context.DynamicPropertySource;

/** An inquiry and payment through production modules with only the external biller simulated. */
@EnabledIfEnvironmentVariable(named = "PAYLINK_HARD_CASES_DB_URL", matches = ".+")
@SpringBootTest(properties = {
		"spring.flyway.enabled=true", "spring.jpa.hibernate.ddl-auto=validate", "spring.sql.init.mode=never",
		"paylink.execution.enabled=false", "paylink.notifications.poll-delay=PT24H"
})
class PostgresCompletePaymentFlowTests {
	private static HttpServer server;
	private static final AtomicInteger INQUIRIES = new AtomicInteger();
	private static final AtomicInteger PAYMENTS = new AtomicInteger();
	@Autowired AccountRegistrationService accounts;
	@Autowired WalletTopUpPort topups;
	@Autowired WalletQueryPort wallets;
	@Autowired BillInquiryService inquiries;
	@Autowired PaymentInitiationService initiation;
	@Autowired PaymentExecutionService execution;
	@Autowired PaymentQueryService queries;
	@Autowired JdbcTemplate db;

	@DynamicPropertySource
	static void properties(DynamicPropertyRegistry properties) throws IOException {
		server = HttpServer.create(new InetSocketAddress("127.0.0.1", 0), 0);
		server.createContext("/v1/inquiries", exchange -> {
			INQUIRIES.incrementAndGet();
			byte[] body = "{\"status\":\"SUCCESS\",\"billerReference\":\"bill-123\","
					.concat("\"customerName\":\"Customer\",\"amount\":10.00,\"currency\":\"EGP\"}")
					.getBytes(StandardCharsets.UTF_8);
			exchange.getResponseHeaders().set("Content-Type", "application/json");
			exchange.sendResponseHeaders(200, body.length);
			try (var stream = exchange.getResponseBody()) { stream.write(body); }
		});
		server.createContext("/v1/payments", exchange -> {
			PAYMENTS.incrementAndGet();
			byte[] body = "{\"status\":\"COMPLETED\",\"billerReference\":\"bill-123\"}"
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
	}

	@AfterAll
	static void stopServer() { if (server != null) { server.stop(0); } }

	@Test
	void registrationTopUpInquiryFraudLimitPaymentAndLedgerWorkTogether() {
		UUID proposedBiller = UUID.randomUUID();
		UUID service = UUID.randomUUID();
		String serviceCode = "POWER-" + service;
		db.update("insert into biller(id,code,name) values (?,'ELECTROCO','Electricity') "
				+ "on conflict (code) do nothing", proposedBiller);
		UUID biller = db.queryForObject("select id from biller where code='ELECTROCO'", UUID.class);
		db.update("insert into biller_service(id,biller_id,service_code,name,min_amount,max_amount) "
				+ "values (?,?,?,'Power',5,10000)", service, biller, serviceCode);
		db.update("insert into service_input_field(id,service_id,field_name,label,data_type,required) "
				+ "values (?,?,'meter','Meter','TEXT',true)", UUID.randomUUID(), service);
		db.update("insert into fee_rule(id,service_id,biller_id,rule_type,fixed_amount,active_from,active_until) "
				+ "values (?,?,?,'FIXED',1,current_timestamp - interval '1 day',current_timestamp + interval '1 day')",
				UUID.randomUUID(), service, biller);
		db.update("insert into limit_rule(id,verification_level,daily_limit,minimum_payment,maximum_payment,"
				+ "active_from,active_until) select ?,'BASIC',5000,5,10000,"
				+ "current_timestamp - interval '1 day',current_timestamp + interval '1 day' "
				+ "where not exists (select 1 from limit_rule where verification_level='BASIC' and active "
				+ "and active_from <= current_timestamp and active_until > current_timestamp)", UUID.randomUUID());
		UUID account = accounts.registerCustomer(new RegisterCustomerCommand("01" + UUID.randomUUID().toString()
				.substring(0, 8), "Test customer", "test-password"));
		topups.topUp(account, Money.of(new BigDecimal("20.00")), "SIMULATED_APPROVED", "topup:" + account);
		var inputs = Map.of("meter", "123");
		var quote = inquiries.inquire(new InquiryCommand(account, null, "ELECTROCO", serviceCode, inputs));
		assertEquals(new BigDecimal("11.00"), quote.totalAmount().amount());
		var command = new PaymentInitiationCommand(account, null, quote.quoteId(), "ELECTROCO", serviceCode, inputs,
				"payment:" + account);
		var result = initiation.initiate(command);
		assertEquals(result, initiation.initiate(command));
		execution.process(result.paymentReference());
		assertEquals(PaymentStatus.COMPLETED, queries.findById(result.paymentId()).orElseThrow().status());
		assertEquals(new BigDecimal("9.00"), wallets.balanceOf(account).available().amount());
		assertEquals(new BigDecimal("0.00"), wallets.balanceOf(account).held().amount());
		assertEquals(1, INQUIRIES.get());
		assertEquals(1, PAYMENTS.get());
		assertTrue(db.queryForObject("select count(*) from payment_attempt where payment_id=?", Integer.class,
				result.paymentId()) > 0);
		assertEquals("COMMITTED", db.queryForObject("select status from daily_payment_limit_reservation "
				+ "where operation_id=?", String.class, result.paymentId().toString()));

		// If a service is disabled after inquiry, the attempt must roll back without consuming the quote.
		var secondQuote = inquiries.inquire(new InquiryCommand(account, null, "ELECTROCO", serviceCode, inputs));
		var secondCommand = new PaymentInitiationCommand(account, null, secondQuote.quoteId(),
				"ELECTROCO", serviceCode, inputs, "disabled:" + account);
		int attemptsBefore = db.queryForObject("select count(*) from payment_attempt where account_id=?",
				Integer.class, account);
		db.update("update biller_service set active=false where id=?", service);
		assertThrows(CatalogNotFoundException.class, () -> initiation.initiate(secondCommand));
		assertEquals(attemptsBefore, db.queryForObject("select count(*) from payment_attempt where account_id=?",
				Integer.class, account));
		assertEquals(0, db.queryForObject("select count(*) from quote_snapshot where quote_id=? "
				+ "and consumed_by_payment_id is not null", Integer.class, secondQuote.quoteId()));
		assertEquals(new BigDecimal("9.00"), wallets.balanceOf(account).available().amount());
		db.update("update biller_service set active=true where id=?", service);
		assertEquals(PaymentStatus.REJECTED, initiation.initiate(secondCommand).status());
	}
}
