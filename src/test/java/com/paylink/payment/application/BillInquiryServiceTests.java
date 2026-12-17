package com.paylink.payment.application;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.math.BigDecimal;
import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.time.ZoneOffset;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.UUID;

import org.junit.jupiter.api.Test;

import com.paylink.contracts.biller.BillerGatewayPort;
import com.paylink.contracts.biller.InquiryRequest;
import com.paylink.contracts.biller.InquiryResult;
import com.paylink.contracts.biller.PaymentSubmission;
import com.paylink.contracts.biller.ProviderOutcome;
import com.paylink.contracts.catalog.BillerCatalogPort;
import com.paylink.contracts.catalog.BillerServiceDefinition;
import com.paylink.contracts.catalog.InputFieldDefinition;
import com.paylink.contracts.common.Money;
import com.paylink.contracts.fee.FeeCalculator;
import com.paylink.contracts.fee.FeeQuote;
import com.paylink.contracts.payment.QuoteConsumptionCommand;
import com.paylink.contracts.payment.QuotePort;
import com.paylink.contracts.payment.QuoteSnapshot;

class BillInquiryServiceTests {
	private static final Instant NOW = Instant.parse("2026-12-12T12:00:00Z");
	private static final UUID ACCOUNT_ID = UUID.randomUUID();
	private static final UUID AGENT_ID = UUID.randomUUID();
	private static final UUID SERVICE_ID = UUID.randomUUID();
	private static final String BILLER_CODE = "ELECTROCO";
	private static final String SERVICE_CODE = "ELECTRICITY";

	@Test
	void inquiryValidatesInputsThenReturnsAnImmutableShortLivedQuote() {
		List<String> calls = new ArrayList<>();
		FakeCatalog catalog = new FakeCatalog(calls);
		FakeGateway gateway = new FakeGateway(calls,
				new InquiryResult(money("350.00"), "inquiry-123"));
		FakeFeeCalculator fees = new FakeFeeCalculator(calls,
				new FeeQuote(money("2.50"), money("352.50"), "rule-123", false));
		FakeQuotePort quotes = new FakeQuotePort(calls);
		BillInquiryService service = newService(catalog, gateway, fees, quotes);
		Map<String, String> inputs = Map.of("meter", "0012345");

		QuoteSnapshot quote = service.inquire(command(inputs));

		assertEquals(List.of("find-service", "validate-inputs", "inquire", "calculate-fee",
				"save-quote"), calls);
		assertEquals(ACCOUNT_ID, quote.accountId());
		assertEquals(AGENT_ID, quote.agentAccountId());
		assertEquals(SERVICE_ID, quote.serviceId());
		assertEquals(BILLER_CODE, quote.billerCode());
		assertEquals(SERVICE_CODE, quote.serviceCode());
		assertNotNull(quote.quoteId());
		assertEquals("350.00", quote.billAmount().amount().toPlainString());
		assertEquals("2.50", quote.feeAmount().amount().toPlainString());
		assertEquals("352.50", quote.totalAmount().amount().toPlainString());
		assertEquals("rule-123", quote.feeRuleReference());
		assertEquals("inquiry-123", quote.providerInquiryReference());
		assertEquals(NOW, quote.createdAt());
		assertEquals(NOW.plus(Duration.ofMinutes(5)), quote.expiresAt());
		assertEquals(BillInquiryService.fingerprint(inputs), quote.customerInputFingerprint());
		assertFalse(quote.customerInputFingerprint().contains("0012345"));
		assertEquals(inputs, gateway.request.customerInputs());
		assertEquals(quote, quotes.savedQuote);
	}

	@Test
	void catalogValidationFailurePreventsBillerInquiryAndFeeCalculation() {
		List<String> calls = new ArrayList<>();
		FakeCatalog catalog = new FakeCatalog(calls);
		catalog.validationFailure = new IllegalArgumentException("invalid meter");
		FakeGateway gateway = new FakeGateway(calls,
				new InquiryResult(money("350.00"), "inquiry-123"));
		FakeFeeCalculator fees = new FakeFeeCalculator(calls,
				new FeeQuote(money("2.50"), money("352.50"), "rule-123", false));

		assertThrows(IllegalArgumentException.class,
				() -> newService(catalog, gateway, fees).inquire(command(Map.of("meter", "bad"))));

		assertEquals(List.of("find-service", "validate-inputs"), calls);
		assertEquals(0, gateway.callCount);
		assertEquals(0, fees.callCount);
	}

	@Test
	void catalogCannotResolveTheRequestToADifferentService() {
		List<String> calls = new ArrayList<>();
		FakeCatalog catalog = new FakeCatalog(calls);
		catalog.serviceOverride = new BillerServiceDefinition(SERVICE_ID, "OTHER_BILLER",
				SERVICE_CODE, true, money("5.00"), money("10000.00"), List.of());
		FakeGateway gateway = new FakeGateway(calls,
				new InquiryResult(money("350.00"), "inquiry-123"));
		FakeFeeCalculator fees = new FakeFeeCalculator(calls,
				new FeeQuote(money("2.50"), money("352.50"), "rule-123", false));

		assertThrows(IllegalStateException.class,
				() -> newService(catalog, gateway, fees).inquire(command(Map.of("meter", "123"))));

		assertEquals(List.of("find-service"), calls);
		assertEquals(0, gateway.callCount);
	}

	@Test
	void billerFailureBecomesRetryableInquiryUnavailable() {
		List<String> calls = new ArrayList<>();
		FakeGateway gateway = new FakeGateway(calls, null);
		gateway.failure = new IllegalStateException("provider timeout");

		BillerInquiryUnavailableException exception = assertThrows(
				BillerInquiryUnavailableException.class,
				() -> newService(new FakeCatalog(calls), gateway,
						new FakeFeeCalculator(calls, null)).inquire(command(Map.of("meter", "123"))));

		assertTrue(exception.getMessage().contains("retry the inquiry"));
		assertEquals(gateway.failure, exception.getCause());
	}

	@Test
	void rejectsBillerAmountOutsideCatalogServiceRangeBeforeFeeCalculation() {
		List<String> calls = new ArrayList<>();
		FakeCatalog catalog = new FakeCatalog(calls);
		FakeGateway gateway = new FakeGateway(calls,
				new InquiryResult(money("4.99"), "inquiry-123"));
		FakeFeeCalculator fees = new FakeFeeCalculator(calls, null);

		assertThrows(BillAmountOutsideServiceRangeException.class,
				() -> newService(catalog, gateway, fees).inquire(command(Map.of("meter", "123"))));

		assertEquals(0, fees.callCount);
	}

	@Test
	void rejectsFeeCalculatorResultWhoseTotalDoesNotMatchTheBillAndFee() {
		List<String> calls = new ArrayList<>();
		FakeFeeCalculator fees = new FakeFeeCalculator(calls,
				new FeeQuote(money("2.50"), money("999.00"), "rule-123", false));

		assertThrows(IllegalStateException.class,
				() -> newService(new FakeCatalog(calls),
						new FakeGateway(calls, new InquiryResult(money("350.00"), "inquiry-123")), fees)
						.inquire(command(Map.of("meter", "123"))));
	}

	@Test
	void canonicalInputFingerprintDoesNotDependOnMapIterationOrder() {
		String first = BillInquiryService.fingerprint(Map.of("meter", "123", "region", "north"));
		String reordered = BillInquiryService.fingerprint(Map.of("region", "north", "meter", "123"));
		String changed = BillInquiryService.fingerprint(Map.of("region", "north", "meter", "124"));

		assertEquals(first, reordered);
		assertNotEquals(first, changed);
	}

	@Test
	void rejectsNonpositiveQuoteLifetime() {
		assertThrows(IllegalArgumentException.class,
				() -> new BillInquiryService(new FakeCatalog(new ArrayList<>()),
						new FakeGateway(new ArrayList<>(), null),
						new FakeFeeCalculator(new ArrayList<>(), null),
						new FakeQuotePort(new ArrayList<>()), fixedClock(), Duration.ZERO));
	}

	private BillInquiryService newService(FakeCatalog catalog, FakeGateway gateway,
			FakeFeeCalculator fees) {
		return newService(catalog, gateway, fees, new FakeQuotePort(new ArrayList<>()));
	}

	private BillInquiryService newService(FakeCatalog catalog, FakeGateway gateway,
			FakeFeeCalculator fees, FakeQuotePort quotes) {
		return new BillInquiryService(catalog, gateway, fees, quotes, fixedClock(),
				Duration.ofMinutes(5));
	}

	private InquiryCommand command(Map<String, String> inputs) {
		return new InquiryCommand(ACCOUNT_ID, AGENT_ID, BILLER_CODE, SERVICE_CODE, inputs);
	}

	private Clock fixedClock() {
		return Clock.fixed(NOW, ZoneOffset.UTC);
	}

	private static Money money(String amount) {
		return Money.of(new BigDecimal(amount));
	}

	private static final class FakeCatalog implements BillerCatalogPort {
		private final List<String> calls;
		private final BillerServiceDefinition service = new BillerServiceDefinition(SERVICE_ID,
				BILLER_CODE, SERVICE_CODE, true, money("5.00"), money("10000.00"),
				List.of(new InputFieldDefinition("meter", true, "STRING", null)));
		private BillerServiceDefinition serviceOverride;
		private RuntimeException validationFailure;

		private FakeCatalog(List<String> calls) {
			this.calls = calls;
		}

		@Override
		public BillerServiceDefinition findActiveService(String billerCode, String serviceCode) {
			calls.add("find-service");
			assertEquals(BILLER_CODE, billerCode);
			assertEquals(SERVICE_CODE, serviceCode);
			return serviceOverride == null ? service : serviceOverride;
		}

		@Override
		public void validateInputs(BillerServiceDefinition serviceDefinition,
				Map<String, String> customerInputs) {
			calls.add("validate-inputs");
			assertEquals(service, serviceDefinition);
			if (validationFailure != null) {
				throw validationFailure;
			}
		}
	}

	private static final class FakeGateway implements BillerGatewayPort {
		private final List<String> calls;
		private final InquiryResult result;
		private int callCount;
		private RuntimeException failure;
		private InquiryRequest request;

		private FakeGateway(List<String> calls, InquiryResult result) {
			this.calls = calls;
			this.result = result;
		}

		@Override
		public InquiryResult inquire(InquiryRequest inquiryRequest) {
			calls.add("inquire");
			callCount++;
			request = inquiryRequest;
			if (failure != null) {
				throw failure;
			}
			return result;
		}

		@Override
		public ProviderOutcome submit(PaymentSubmission submission) {
			throw new UnsupportedOperationException("inquiry must not submit a payment");
		}

		@Override
		public ProviderOutcome queryStatus(String paymentReference) {
			throw new UnsupportedOperationException("inquiry must not query payment status");
		}
	}

	private static final class FakeFeeCalculator implements FeeCalculator {
		private final List<String> calls;
		private final FeeQuote result;
		private int callCount;

		private FakeFeeCalculator(List<String> calls, FeeQuote result) {
			this.calls = calls;
			this.result = result;
		}

		@Override
		public FeeQuote quote(UUID serviceId, Money billAmount) {
			calls.add("calculate-fee");
			callCount++;
			assertEquals(SERVICE_ID, serviceId);
			assertEquals(money("350.00"), billAmount);
			return result;
		}

		@Override
		public Money agentCommission(Money actualFee) {
			throw new UnsupportedOperationException("inquiry does not calculate a commission");
		}
	}

	private static final class FakeQuotePort implements QuotePort {
		private final List<String> calls;
		private QuoteSnapshot savedQuote;

		private FakeQuotePort(List<String> calls) {
			this.calls = calls;
		}

		@Override
		public void save(QuoteSnapshot quote) {
			calls.add("save-quote");
			savedQuote = quote;
		}

		@Override
		public QuoteSnapshot consume(QuoteConsumptionCommand command) {
			throw new UnsupportedOperationException("consumption is tested by the persistence adapter");
		}
	}
}
