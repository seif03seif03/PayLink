package com.paylink.payment;

import com.paylink.biller.integration.BillerGateway;
import com.paylink.biller.integration.BillerGatewayFactory;
import com.paylink.biller.integration.InquiryRequest;
import com.paylink.biller.integration.PaymentSubmission;
import com.paylink.biller.integration.resolution.PaymentEvidence;
import com.paylink.catalog.api.BillerServiceView;
import com.paylink.catalog.api.BillerView;
import com.paylink.catalog.api.BillerCatalogPort;
import com.paylink.contracts.common.Money;
import com.paylink.contracts.wallet.CaptureFundsCommand;
import com.paylink.contracts.wallet.AgentCashTransferPort;
import com.paylink.contracts.wallet.HoldFundsCommand;
import com.paylink.contracts.wallet.ReleaseFundsCommand;
import com.paylink.contracts.wallet.WalletPort;
import com.paylink.contracts.wallet.WalletTopUpPort;
import com.paylink.biller.integration.resolution.PaymentResolution;
import com.paylink.biller.integration.resolution.PaymentResolutionPort;
import java.math.BigDecimal;
import java.math.RoundingMode;
import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.sql.Timestamp;
import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.time.LocalDate;
import java.time.ZoneId;
import java.util.HexFormat;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Optional;
import java.util.UUID;

import org.springframework.beans.factory.annotation.Value;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Service;
import org.springframework.transaction.PlatformTransactionManager;
import org.springframework.transaction.TransactionDefinition;
import org.springframework.transaction.support.TransactionTemplate;
import tools.jackson.core.JacksonException;
import tools.jackson.databind.ObjectMapper;

@Service
public class PaymentProcessingService implements PaymentResolutionPort {

	private static final ZoneId BUSINESS_ZONE = ZoneId.of("Africa/Cairo");
	private static final BigDecimal MIN_PAYMENT = new BigDecimal("5.00");
	private static final BigDecimal MAX_PAYMENT = new BigDecimal("10000.00");
	private static final BigDecimal AGENT_COMMISSION_RATE = new BigDecimal("0.40");
	private final JdbcTemplate jdbc;
	private final PaymentQuoteRepository quoteRepository;
	private final WalletPort walletPort;
	private final AgentCashTransferPort agentCashTransferPort;
	private final WalletTopUpPort walletTopUpPort;
	private final BillerCatalogPort catalog;
	private final BillerGatewayFactory gatewayFactory;
	private final PaymentSubmissionCoordinator submissionCoordinator;
	private final ObjectMapper objectMapper;
	private final Clock clock;
	private final TransactionTemplate transactions;
	private final Duration quoteLifetime;
	private final BigDecimal fixedUtilityFee;
	private final BigDecimal mobileRate;
	private final BigDecimal mobileMinimumFee;

	public PaymentProcessingService(
			JdbcTemplate jdbc,
			PaymentQuoteRepository quoteRepository,
			WalletPort walletPort,
			AgentCashTransferPort agentCashTransferPort,
			WalletTopUpPort walletTopUpPort,
			BillerCatalogPort catalog,
			BillerGatewayFactory gatewayFactory,
			PaymentSubmissionCoordinator submissionCoordinator,
			ObjectMapper objectMapper,
			Clock clock,
			PlatformTransactionManager transactionManager,
			@Value("${paylink.payment.quote-lifetime:PT5M}") Duration quoteLifetime,
			@Value("${paylink.payment.utility-fee:2.50}") BigDecimal fixedUtilityFee,
			@Value("${paylink.payment.mobile-rate:0.015}") BigDecimal mobileRate,
			@Value("${paylink.payment.mobile-minimum-fee:1.00}") BigDecimal mobileMinimumFee) {
		this.jdbc = jdbc;
		this.quoteRepository = quoteRepository;
		this.walletPort = walletPort;
		this.agentCashTransferPort = agentCashTransferPort;
		this.walletTopUpPort = walletTopUpPort;
		this.catalog = catalog;
		this.gatewayFactory = gatewayFactory;
		this.submissionCoordinator = submissionCoordinator;
		this.objectMapper = objectMapper;
		this.clock = clock;
		this.transactions = new TransactionTemplate(transactionManager);
		this.transactions.setIsolationLevel(TransactionDefinition.ISOLATION_READ_COMMITTED);
		this.quoteLifetime = quoteLifetime;
		this.fixedUtilityFee = fixedUtilityFee;
		this.mobileRate = mobileRate;
		this.mobileMinimumFee = mobileMinimumFee;
	}

	public PaymentQuoteView quote(String ownerId, PaymentQuoteRequest request) {
		return quote(ownerId, request, null);
	}

	public PaymentQuoteView quote(String ownerId, PaymentQuoteRequest request, UUID agentAccountId) {
		BillerServiceView service = findService(request.serviceId());
		var validation = catalog.validateInputs(service.id(), request.customerInputs());
		if (!validation.valid()) {
			throw new IllegalArgumentException("Invalid biller inputs: " + validation.errors());
		}
		BillerView biller = findBiller(service.id());
		BillerGateway gateway = gatewayFactory.forBiller(biller.code());
		var inquiry = gateway.inquire(new InquiryRequest(biller.code(), service.serviceCode(), request.customerInputs()));
		if (inquiry.billAmount().compareTo(service.minimumAmount()) < 0
				|| inquiry.billAmount().compareTo(service.maximumAmount()) > 0) {
			throw new IllegalArgumentException("Inquired amount is outside the service amount range");
		}
		BigDecimal fee = feeFor(service.serviceCode(), inquiry.billAmount());
		Instant expiresAt = clock.instant().plus(quoteLifetime);
		UUID quoteId = UUID.randomUUID();
		jdbc.update("""
				INSERT INTO payment_quote (quote_id, owner_id, agent_account_id, service_id, biller_code, biller_reference,
				customer_inputs, bill_amount, fee_amount, total_amount, expires_at)
				VALUES (?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?)
				""", quoteId, ownerId, agentAccountId, service.id(), biller.code(), inquiry.billerReference(),
				serialize(request.customerInputs()), inquiry.billAmount(), fee,
				inquiry.billAmount().add(fee), Timestamp.from(expiresAt));
		return new PaymentQuoteView(quoteId, biller.code(), inquiry.billerReference(), inquiry.billAmount(),
				fee, inquiry.billAmount().add(fee), expiresAt);
	}

	public void topUpByCard(String ownerId, String paymentToken, BigDecimal amount, String operationId) {
		validateMoney(amount, "top-up amount");
		walletTopUpPort.topUp(accountId(ownerId), Money.of(amount), paymentToken, operationId);
	}

	public void transferAgentCash(String agentId, String customerId, BigDecimal amount, String operationId) {
		validateMoney(amount, "cash transfer amount");
		agentCashTransferPort.transferAgentCash(
				accountId(agentId), accountId(customerId), Money.of(amount), operationId);
	}

	public PaymentReceipt pay(String ownerId, UUID quoteId, String idempotencyKey) {
		return pay(ownerId, quoteId, idempotencyKey, null);
	}

	public PaymentReceipt pay(String ownerId, UUID quoteId, String idempotencyKey, UUID agentAccountId) {
		if (idempotencyKey == null || idempotencyKey.isBlank() || idempotencyKey.length() > 255) {
			throw new IllegalArgumentException("A valid Idempotency-Key header is required");
		}
		Boolean allowed = transactions.execute(status -> recordAttempt(ownerId, idempotencyKey));
		if (!Boolean.TRUE.equals(allowed)) {
			throw new IllegalArgumentException("Account is temporarily blocked by the payment velocity rule");
		}
		String reference = "PL-" + UUID.randomUUID();
		PaymentSubmission submission = transactions.execute(
				status -> reserve(ownerId, quoteId, idempotencyKey, reference, agentAccountId));
		if (submission == null) {
			throw new IllegalStateException("Payment reservation did not produce a biller request");
		}
		submissionCoordinator.submit(submission, () -> markSentToBiller(submission.paymentReference()), this::resolve);
		return receipt(reference);
	}

	private PaymentSubmission reserve(String ownerId, UUID quoteId, String key, String reference, UUID agentAccountId) {
		List<PaymentReceipt> prior = jdbc.query("""
				SELECT p.payment_reference, p.status, p.bill_amount, p.fee_amount, p.total_amount
				FROM payment_record_idempotency i JOIN payment_record p ON p.payment_reference = i.payment_reference
				WHERE i.owner_id = ? AND i.idempotency_key = ?
				""", (rs, row) -> new PaymentReceipt(rs.getString(1), rs.getString(2),
				rs.getBigDecimal(3), rs.getBigDecimal(4), rs.getBigDecimal(5)), ownerId, key);
		if (!prior.isEmpty()) {			PaymentReceipt old = prior.getFirst();
			String oldFingerprint = jdbc.queryForObject(
					"SELECT request_fingerprint FROM payment_record_idempotency WHERE owner_id = ? AND idempotency_key = ?",
					String.class, ownerId, key);
			if (!fingerprint(quoteId.toString()).equals(oldFingerprint)) {
				throw new IdempotencyConflictException();
			}
			throw new ExistingPaymentException(old);
		}
		var rows = jdbc.query("""
				SELECT agent_account_id, service_id, biller_code, biller_reference, customer_inputs, bill_amount,
				fee_amount, total_amount, expires_at FROM payment_quote
				WHERE quote_id = ? AND owner_id = ? FOR UPDATE
				""", (rs, row) -> new QuoteData(rs.getObject(1, UUID.class), rs.getObject(2, UUID.class),
				rs.getString(3), rs.getString(4), rs.getString(5), rs.getBigDecimal(6),
				rs.getBigDecimal(7), rs.getBigDecimal(8), rs.getTimestamp(9).toInstant()), quoteId, ownerId);
		if (rows.isEmpty()) {
			throw new IllegalArgumentException("Quote was not found for this customer");
		}
		QuoteData quote = rows.getFirst();
		if (!Objects.equals(quote.agentAccountId(), agentAccountId)) {
			throw new IllegalArgumentException("Quote was created for a different account role");
		}
		if (!quote.expiresAt().isAfter(clock.instant())) {
			throw new IllegalArgumentException("Quote has expired");
		}
		if (quote.billAmount().compareTo(MIN_PAYMENT) < 0 || quote.billAmount().compareTo(MAX_PAYMENT) > 0) {
			throw new IllegalArgumentException("Payment amount must be between 5 and 10,000 EGP");
		}
		var wallet = jdbc.query("SELECT verification_level, blocked_until FROM payment_wallet WHERE owner_id = ? FOR UPDATE",
				(rs, row) -> new WalletData(rs.getString(1), rs.getTimestamp(2) == null ? null : rs.getTimestamp(2).toInstant()), ownerId);
		if (wallet.isEmpty()) {
			throw new InsufficientFundsException();
		}
		WalletData walletData = wallet.getFirst();
		if (walletData.blockedUntil() != null && walletData.blockedUntil().isAfter(clock.instant())) {
			throw new IllegalArgumentException("Account is temporarily blocked");
		}
		UUID accountId = accountId(ownerId);
		BigDecimal available = walletPort.balanceOf(accountId).available().amount();
		if (available.compareTo(quote.totalAmount()) < 0) {
			throw new InsufficientFundsException();
		}
		BigDecimal dailyLimit = "VERIFIED".equalsIgnoreCase(walletData.verificationLevel())
				? new BigDecimal("30000.00") : new BigDecimal("5000.00");
		BigDecimal pendingAndCompleted = jdbc.queryForObject("""
				SELECT COALESCE(SUM(total_amount), 0) FROM payment_record
				WHERE owner_id = ? AND created_at >= ? AND status IN
				('COMPLETED', 'FUNDS_HELD', 'SENT_TO_BILLER', 'UNKNOWN')
				""", BigDecimal.class, ownerId,
				Timestamp.from(LocalDate.now(clock.withZone(BUSINESS_ZONE)).atStartOfDay(BUSINESS_ZONE).toInstant()));
		if (pendingAndCompleted.add(quote.totalAmount()).compareTo(dailyLimit) > 0) {
			throw new IllegalArgumentException("Daily payment limit exceeded");
		}
		Instant now = clock.instant();
		if (!quoteRepository.consume(quoteId, ownerId, now)) {
			throw new IllegalArgumentException("Quote has already been consumed or has expired");
		}
		UUID paymentId = paymentId(reference);
		jdbc.update("""
				INSERT INTO payment_record (payment_id, payment_reference, owner_id, agent_account_id, service_id, biller_code, biller_reference,
				bill_amount, fee_amount, total_amount, status, created_at, updated_at)
				VALUES (?, ?, ?, ?, ?, ?, ?, ?, ?, ?, 'INITIATED', ?, ?)
				""", paymentId, reference, ownerId, quote.agentAccountId(), quote.serviceId(),
				quote.billerCode(), quote.billerReference(),
				quote.billAmount(), quote.feeAmount(), quote.totalAmount(), Timestamp.from(now), Timestamp.from(now));
		var hold = walletPort.hold(new HoldFundsCommand(
				accountId, paymentId, Money.of(quote.totalAmount()), "PAYMENT-" + reference + "-HOLD"));
		if (!hold.held()) {
			throw new InsufficientFundsException();
		}
		jdbc.update("UPDATE payment_record SET status = 'FUNDS_HELD', updated_at = ? WHERE payment_reference = ?",
				Timestamp.from(now), reference);
		jdbc.update("INSERT INTO payment_status_history VALUES (?, ?, ?, ?, ?, ?)", UUID.randomUUID(),
			reference, "INITIATED", "FUNDS_HELD", "Funds reserved", Timestamp.from(now));
		jdbc.update("INSERT INTO payment_record_idempotency VALUES (?, ?, ?, ?, ?)", ownerId, key,
			fingerprint(quoteId.toString()), reference, Timestamp.from(now));
		return new PaymentSubmission(quote.billerCode(), reference, quote.billerReference(), quote.billAmount(),
			deserialize(quote.customerInputs()));
	}

	private void markSentToBiller(String reference) {
		Instant now = clock.instant();
		int updated = jdbc.update("UPDATE payment_record SET status = 'SENT_TO_BILLER', updated_at = ? "
				+ "WHERE payment_reference = ? AND status = 'FUNDS_HELD'", Timestamp.from(now), reference);
		if (updated != 1) {
			throw new IllegalStateException("Payment cannot transition from FundsHeld to SentToBiller");
		}
		jdbc.update("INSERT INTO payment_status_history VALUES (?, ?, 'FUNDS_HELD', 'SENT_TO_BILLER', ?, ?)",
				UUID.randomUUID(), reference, "Biller request sent", Timestamp.from(now));
	}

	private boolean recordAttempt(String ownerId, String idempotencyKey) {
		jdbc.update("INSERT INTO payment_wallet (owner_id) VALUES (?) ON CONFLICT (owner_id) DO NOTHING", ownerId);
		lockWallets(List.of(ownerId));
		var wallet = jdbc.query("SELECT blocked_until FROM payment_wallet WHERE owner_id = ?",
				(rs, row) -> rs.getTimestamp(1) == null ? null : rs.getTimestamp(1).toInstant(), ownerId);
		if (!wallet.isEmpty() && wallet.getFirst() != null && wallet.getFirst().isAfter(clock.instant())) {
			return false;
		}
		int inserted = jdbc.update("INSERT INTO payment_record_attempt VALUES (?, ?, ?) ON CONFLICT DO NOTHING",
				ownerId, idempotencyKey, Timestamp.from(clock.instant()));
		if (inserted == 0) {
			return true;
		}
		Instant now = clock.instant();
		Integer attemptCount = jdbc.queryForObject(
				"SELECT COUNT(*) FROM payment_record_attempt WHERE owner_id = ? AND attempted_at > ?",
				Integer.class, ownerId, Timestamp.from(now.minusSeconds(60)));
		if (attemptCount != null && attemptCount > 5) {
			jdbc.update("UPDATE payment_wallet SET blocked_until = ? WHERE owner_id = ?",
					Timestamp.from(now.plus(Duration.ofMinutes(10))), ownerId);
			return false;
		}
		return true;
	}

	@Override
	public Optional<PaymentEvidence> findByReference(String paymentReference) {
		return jdbc.query("SELECT payment_reference, biller_code, status, bill_amount FROM payment_record WHERE payment_reference = ?",
				(rs, row) -> new PaymentEvidence(rs.getString(1), rs.getString(2), rs.getString(3), rs.getBigDecimal(4)),
				paymentReference).stream().findFirst();
	}

	@Override
	public List<PaymentEvidence> findUnknownByBillerAndDate(String billerCode, LocalDate businessDate) {
		return jdbc.query("""
				SELECT payment_reference, biller_code, status, bill_amount FROM payment_record
				WHERE biller_code = ? AND status = 'UNKNOWN' AND created_at >= ? AND created_at < ?
				""", (rs, row) -> new PaymentEvidence(rs.getString(1), rs.getString(2), rs.getString(3), rs.getBigDecimal(4)),
				billerCode, Timestamp.from(businessDate.atStartOfDay(BUSINESS_ZONE).toInstant()),
				Timestamp.from(businessDate.plusDays(1).atStartOfDay(BUSINESS_ZONE).toInstant()));
	}

	@Override
	public void resolve(PaymentResolution resolution) {
		transactions.executeWithoutResult(status -> {
			int inserted = jdbc.update("INSERT INTO payment_resolution_event VALUES (?, ?, ?, ?) ON CONFLICT (resolution_id) DO NOTHING",
					resolution.eventId(), resolution.paymentReference(), resolution.outcome().name(),
					Timestamp.from(clock.instant()));
			if (inserted == 0) {
				return;
			}
			var records = jdbc.query("""
					SELECT payment_id, owner_id, status, agent_account_id, bill_amount, fee_amount, total_amount
					FROM payment_record WHERE payment_reference = ? FOR UPDATE
					""", (rs, row) -> new ResolutionData(
						rs.getObject(1, UUID.class), rs.getString(2), rs.getString(3),
						rs.getObject(4, UUID.class), rs.getBigDecimal(5), rs.getBigDecimal(6), rs.getBigDecimal(7)),
					resolution.paymentReference());
			if (records.isEmpty()) {
				throw new IllegalArgumentException("Payment reference not found");
			}
			ResolutionData payment = records.getFirst();
			if (resolution.billAmount() == null || payment.billAmount().compareTo(resolution.billAmount()) != 0) {
				throw new IllegalArgumentException("Resolution amount does not match the stored payment amount");
			}
			if (List.of("COMPLETED", "FAILED", "REJECTED", "REFUNDED").contains(payment.status())) {
				return;
			}
			String next = switch (resolution.outcome()) {
				case COMPLETED -> "COMPLETED";
				case FAILED -> "FAILED";
				case UNKNOWN -> "UNKNOWN";
				case ACCEPTED -> "SENT_TO_BILLER";
			};
			if (payment.status().equals(next)) {
				return;
			}
			if ("COMPLETED".equals(next)) {
				BigDecimal commission = payment.agentAccountId() == null
						? BigDecimal.ZERO
						: payment.feeAmount().multiply(AGENT_COMMISSION_RATE).setScale(2, RoundingMode.HALF_UP);
				walletPort.capture(new CaptureFundsCommand(
						payment.paymentId(),
						"PAYMENT-" + resolution.paymentReference() + "-CAPTURE",
						Money.of(payment.billAmount()),
						Money.of(payment.feeAmount()),
						payment.agentAccountId(),
						Money.of(commission)));
			} else if ("FAILED".equals(next)) {
				walletPort.release(new ReleaseFundsCommand(
						payment.paymentId(),
						"PAYMENT-" + resolution.paymentReference() + "-RELEASE",
						resolution.message()));
			}
			Instant now = clock.instant();
			String persistedStatus = "FAILED".equals(next) ? "REFUNDED" : next;
			jdbc.update("UPDATE payment_record SET status = ?, updated_at = ? WHERE payment_reference = ?",
				persistedStatus, Timestamp.from(now), resolution.paymentReference());
			jdbc.update("INSERT INTO payment_status_history VALUES (?, ?, ?, ?, ?, ?)", UUID.randomUUID(),
				resolution.paymentReference(), payment.status(), next, resolution.message(), Timestamp.from(now));
			if ("FAILED".equals(next)) {
				jdbc.update("INSERT INTO payment_status_history VALUES (?, ?, ?, ?, ?, ?)", UUID.randomUUID(),
						resolution.paymentReference(), "FAILED", "REFUNDED", "Held funds released", Timestamp.from(now));
			}
		});
	}

	public PaymentReceipt receipt(String reference) {
		return jdbc.queryForObject("SELECT payment_reference, status, bill_amount, fee_amount, total_amount FROM payment_record WHERE payment_reference = ?",
				(rs, row) -> new PaymentReceipt(rs.getString(1), rs.getString(2), rs.getBigDecimal(3),
						rs.getBigDecimal(4), rs.getBigDecimal(5)), reference);
	}

	private void lockWallets(List<String> owners) {
		for (String owner : owners) {
			jdbc.query("SELECT owner_id FROM payment_wallet WHERE owner_id = ? FOR UPDATE",
					(rs, row) -> rs.getString(1), owner);
		}
	}

	private void validateMoney(BigDecimal amount, String label) {
		if (amount == null || amount.signum() <= 0 || amount.stripTrailingZeros().scale() > 2) {
			throw new IllegalArgumentException(label + " must be positive with at most two decimals");
		}
	}

	private UUID accountId(String value) {
		try {
			return UUID.fromString(value);
		} catch (IllegalArgumentException exception) {
			throw new IllegalArgumentException("Account identifiers must be UUIDs", exception);
		}
	}

	private UUID paymentId(String reference) {
		return UUID.fromString(reference.substring("PL-".length()));
	}

	private BillerServiceView findService(UUID id) {
		return catalog.listAvailableBillers().stream().flatMap(biller -> biller.services().stream())
				.filter(service -> service.id().equals(id)).findFirst()
				.orElseThrow(() -> new IllegalArgumentException("Active biller service not found"));
	}

	private BillerView findBiller(UUID serviceId) {
		return catalog.listAvailableBillers().stream().filter(biller -> biller.services().stream()
				.anyMatch(service -> service.id().equals(serviceId))).findFirst()
				.orElseThrow(() -> new IllegalArgumentException("Active biller not found"));
	}

	private BigDecimal feeFor(String serviceCode, BigDecimal amount) {
		String code = serviceCode.toUpperCase(java.util.Locale.ROOT);
		if (code.contains("MOBILE") || code.contains("TOPUP")) {
			return amount.multiply(mobileRate).max(mobileMinimumFee).setScale(2, java.math.RoundingMode.HALF_UP);
		}
		if (code.contains("INTERNET")) {
			return amount.compareTo(new BigDecimal("200.00")) <= 0
					? new BigDecimal("2.00") : new BigDecimal("4.00");
		}
		return fixedUtilityFee.setScale(2, java.math.RoundingMode.HALF_UP);
	}

	private String serialize(Map<String, String> values) {
		try {
			return objectMapper.writeValueAsString(values);
		} catch (JacksonException exception) {
			throw new IllegalArgumentException("Unable to store biller inputs", exception);
		}
	}

	private Map<String, String> deserialize(String values) {
		try {
			return objectMapper.readValue(values, objectMapper.getTypeFactory().constructMapType(Map.class, String.class, String.class));
		} catch (JacksonException exception) {
			throw new IllegalStateException("Stored quote data is invalid", exception);
		}
	}

	private String fingerprint(String value) {
		try {
			return HexFormat.of().formatHex(MessageDigest.getInstance("SHA-256")
					.digest(value.getBytes(StandardCharsets.UTF_8)));
		} catch (NoSuchAlgorithmException exception) {
			throw new IllegalStateException("SHA-256 unavailable", exception);
		}
	}

	private record QuoteData(UUID agentAccountId, UUID serviceId, String billerCode, String billerReference, String customerInputs,
			BigDecimal billAmount, BigDecimal feeAmount, BigDecimal totalAmount, Instant expiresAt) { }

	private record ResolutionData(UUID paymentId, String ownerId, String status, UUID agentAccountId,
			BigDecimal billAmount, BigDecimal feeAmount, BigDecimal totalAmount) { }

	private record WalletData(String verificationLevel, Instant blockedUntil) { }
}
