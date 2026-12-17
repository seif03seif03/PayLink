package com.paylink.payment.application;

import java.io.ByteArrayOutputStream;
import java.io.DataOutputStream;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.util.HexFormat;
import java.util.Map;
import java.util.Objects;
import java.util.UUID;

import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Service;

import com.paylink.contracts.biller.BillerGatewayPort;
import com.paylink.contracts.biller.InquiryRequest;
import com.paylink.contracts.biller.InquiryResult;
import com.paylink.contracts.catalog.BillerCatalogPort;
import com.paylink.contracts.catalog.BillerServiceDefinition;
import com.paylink.contracts.common.Money;
import com.paylink.contracts.fee.FeeCalculator;
import com.paylink.contracts.fee.FeeQuote;
import com.paylink.contracts.payment.QuotePort;
import com.paylink.contracts.payment.QuoteSnapshot;

/** Orchestrates input validation, biller inquiry, fee calculation, and quote creation. */
@Service
public class BillInquiryService {
	private static final String FINGERPRINT_VERSION = "paylink-customer-input-v1";

	private final BillerCatalogPort catalog;
	private final BillerGatewayPort billerGateway;
	private final FeeCalculator feeCalculator;
	private final QuotePort quotePort;
	private final Clock clock;
	private final Duration quoteTtl;

	public BillInquiryService(BillerCatalogPort catalog, BillerGatewayPort billerGateway,
			FeeCalculator feeCalculator, QuotePort quotePort, Clock clock,
			@Value("${paylink.quote.ttl:5m}") Duration quoteTtl) {
		this.catalog = Objects.requireNonNull(catalog, "catalog must not be null");
		this.billerGateway = Objects.requireNonNull(billerGateway,
				"billerGateway must not be null");
		this.feeCalculator = Objects.requireNonNull(feeCalculator,
				"feeCalculator must not be null");
		this.quotePort = Objects.requireNonNull(quotePort, "quotePort must not be null");
		this.clock = Objects.requireNonNull(clock, "clock must not be null");
		this.quoteTtl = Objects.requireNonNull(quoteTtl, "quoteTtl must not be null");
		if (quoteTtl.isZero() || quoteTtl.isNegative()) {
			throw new IllegalArgumentException("quoteTtl must be positive");
		}
	}

	public QuoteSnapshot inquire(InquiryCommand command) {
		Objects.requireNonNull(command, "command must not be null");
		BillerServiceDefinition service = Objects.requireNonNull(
				catalog.findActiveService(command.billerCode(), command.serviceCode()),
				"catalog returned no service");
		if (!service.active()) {
			throw new IllegalStateException("Catalog returned an inactive service");
		}
		Objects.requireNonNull(service.serviceId(), "catalog returned no service id");
		if (!command.billerCode().equals(service.billerCode())
				|| !command.serviceCode().equals(service.serviceCode())) {
			throw new IllegalStateException("Catalog resolved a different biller service");
		}
		catalog.validateInputs(service, command.customerInputs());

		InquiryResult inquiryResult;
		try {
			inquiryResult = Objects.requireNonNull(billerGateway.inquire(new InquiryRequest(
					service.serviceId(), command.billerCode(), command.serviceCode(),
					command.customerInputs())), "biller returned no inquiry result");
		} catch (RuntimeException exception) {
			throw new BillerInquiryUnavailableException(command.billerCode(), exception);
		}

		Money billAmount = Objects.requireNonNull(inquiryResult.billAmount(),
				"biller returned no bill amount");
		if (billAmount.amount().signum() < 0) {
			throw new IllegalStateException("Biller returned a negative bill amount");
		}
		validateServiceAmount(service, billAmount);

		FeeQuote feeQuote = Objects.requireNonNull(feeCalculator.quote(service.serviceId(), billAmount),
				"fee calculator returned no quote");
		validateFeeQuote(billAmount, feeQuote);

		Instant createdAt = clock.instant();
		QuoteSnapshot snapshot = new QuoteSnapshot(UUID.randomUUID(), command.accountId(), command.agentAccountId(),
				service.serviceId(), command.billerCode(), command.serviceCode(),
				fingerprint(command.customerInputs()), billAmount, feeQuote.fee(), feeQuote.total(),
				feeQuote.appliedRuleReference(), createdAt, createdAt.plus(quoteTtl),
				inquiryResult.providerInquiryReference());
		quotePort.save(snapshot);
		return snapshot;
	}

	static String fingerprint(Map<String, String> customerInputs) {
		Objects.requireNonNull(customerInputs, "customerInputs must not be null");
		try {
			ByteArrayOutputStream bytes = new ByteArrayOutputStream();
			try (DataOutputStream output = new DataOutputStream(bytes)) {
				writeValue(output, FINGERPRINT_VERSION);
				for (Map.Entry<String, String> input : customerInputs.entrySet().stream()
						.sorted(Map.Entry.comparingByKey()).toList()) {
					writeValue(output, input.getKey());
					writeValue(output, input.getValue());
				}
			}
			MessageDigest digest = MessageDigest.getInstance("SHA-256");
			return HexFormat.of().formatHex(digest.digest(bytes.toByteArray()));
		} catch (IOException exception) {
			throw new IllegalStateException("Could not fingerprint customer inputs", exception);
		} catch (NoSuchAlgorithmException exception) {
			throw new IllegalStateException("SHA-256 is unavailable", exception);
		}
	}

	private static void writeValue(DataOutputStream output, String value) throws IOException {
		byte[] encoded = value.getBytes(StandardCharsets.UTF_8);
		output.writeInt(encoded.length);
		output.write(encoded);
	}

	private static void validateServiceAmount(BillerServiceDefinition service, Money amount) {
		if ((service.minimumAmount() != null
				&& amount.amount().compareTo(service.minimumAmount().amount()) < 0)
				|| (service.maximumAmount() != null
						&& amount.amount().compareTo(service.maximumAmount().amount()) > 0)) {
			throw new BillAmountOutsideServiceRangeException(service.serviceId());
		}
	}

	private static void validateFeeQuote(Money billAmount, FeeQuote feeQuote) {
		Money fee = Objects.requireNonNull(feeQuote.fee(), "fee calculator returned no fee");
		Money total = Objects.requireNonNull(feeQuote.total(), "fee calculator returned no total");
		if (fee.amount().signum() < 0 || !total.amount().equals(billAmount.amount().add(fee.amount()))) {
			throw new IllegalStateException("Fee calculator returned an invalid fee quote");
		}
		if (feeQuote.appliedRuleReference() == null
				|| feeQuote.appliedRuleReference().isBlank()) {
			throw new IllegalStateException("Fee calculator returned no rule reference");
		}
	}
}
