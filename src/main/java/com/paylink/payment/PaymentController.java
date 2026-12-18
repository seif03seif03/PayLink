package com.paylink.payment;

import jakarta.validation.Valid;
import java.util.UUID;
import java.math.BigDecimal;

import org.springframework.http.HttpStatus;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestHeader;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/api/payments")
public class PaymentController {

	private final PaymentProcessingService paymentService;

	public PaymentController(PaymentProcessingService paymentService) {
		this.paymentService = paymentService;
	}

	@PostMapping("/quotes")
	@ResponseStatus(HttpStatus.CREATED)
	public PaymentQuoteView quote(
			@AuthenticationPrincipal Jwt jwt,
			@Valid @RequestBody PaymentQuoteRequest request) {
		return paymentService.quote(requireOwner(jwt), request, agentAccountId(jwt));
	}

	@PostMapping
	@ResponseStatus(HttpStatus.CREATED)
	public PaymentReceipt pay(
			@AuthenticationPrincipal Jwt jwt,
			@RequestHeader("Idempotency-Key") String idempotencyKey,
			@RequestBody ConfirmPaymentRequest request) {
		return paymentService.pay(requireOwner(jwt), request.quoteId(), idempotencyKey, agentAccountId(jwt));
	}

	@PostMapping("/wallet/card-topups")
	@ResponseStatus(HttpStatus.NO_CONTENT)
	public void topUpByCard(@AuthenticationPrincipal Jwt jwt,
			@RequestHeader("Idempotency-Key") String operationId,
			@RequestBody CardTopUpRequest request) {
		paymentService.topUpByCard(requireOwner(jwt), request.paymentToken(), request.amount(), operationId);
	}

	@PostMapping("/wallet/agent-cash")
	@ResponseStatus(HttpStatus.NO_CONTENT)
	public void transferAgentCash(
			@AuthenticationPrincipal Jwt jwt,
			@RequestHeader("Idempotency-Key") String operationId,
			@RequestBody AgentCashRequest request) {
		paymentService.transferAgentCash(requireOwner(jwt), request.customerId(), request.amount(), operationId);
	}

	private String requireOwner(Jwt jwt) {
		if (jwt == null || jwt.getSubject() == null || jwt.getSubject().isBlank()) {
			throw new IllegalStateException("An authenticated customer is required");
		}
		return jwt.getSubject();
	}

	private UUID agentAccountId(Jwt jwt) {
		if (jwt != null && jwt.getClaimAsStringList("roles") != null
				&& jwt.getClaimAsStringList("roles").contains("AGENT")) {
			return UUID.fromString(requireOwner(jwt));
		}
		return null;
	}

	public record ConfirmPaymentRequest(UUID quoteId) {
	}

	public record CardTopUpRequest(String paymentToken, BigDecimal amount) {
	}

	public record AgentCashRequest(String customerId, BigDecimal amount) {
	}
}
