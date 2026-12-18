package com.paylink.payment.api;

import java.util.Map;
import java.util.List;
import java.util.UUID;
import java.time.Instant;

import jakarta.validation.Valid;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;

import org.springframework.http.HttpStatus;
import org.springframework.beans.factory.ObjectProvider;
import org.springframework.web.server.ResponseStatusException;
import org.springframework.security.access.AccessDeniedException;
import org.springframework.security.core.Authentication;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestHeader;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;

import com.fasterxml.jackson.annotation.JsonAnySetter;
import com.paylink.contracts.audit.AuditPort;
import com.paylink.contracts.audit.AuditRecordCommand;
import com.paylink.contracts.payment.QuoteSnapshot;
import com.paylink.contracts.notification.NotificationChannel;
import com.paylink.notification.application.NotificationDeliveryStatus;
import com.paylink.notification.application.NotificationStore;
import com.paylink.payment.application.BillInquiryService;
import com.paylink.payment.application.InquiryCommand;
import com.paylink.payment.application.PaymentAccessService;
import com.paylink.payment.application.PaymentInitiationCommand;
import com.paylink.payment.application.PaymentInitiationResult;
import com.paylink.payment.application.PaymentInitiationService;
import com.paylink.payment.application.PaymentNotFoundException;
import com.paylink.payment.application.PaymentQueryService;
import com.paylink.payment.application.PaymentStatusView;
import com.paylink.payment.application.PaymentSupportDetails;
import com.paylink.payment.application.PaymentSupportDetailsRepository;

@RestController
@RequestMapping("/api/payments")
public class PaymentController {
	private final BillInquiryService inquiry;
	private final PaymentInitiationService initiation;
	private final PaymentQueryService queries;
	private final PaymentAccessService access;
	private final ObjectProvider<AuditPort> audit;
	private final NotificationStore notifications;
	private final PaymentSupportDetailsRepository details;

	public PaymentController(BillInquiryService inquiry, PaymentInitiationService initiation,
			PaymentQueryService queries, PaymentAccessService access, ObjectProvider<AuditPort> audit,
			NotificationStore notifications, PaymentSupportDetailsRepository details) {
		this.inquiry = inquiry;
		this.initiation = initiation;
		this.queries = queries;
		this.access = access;
		this.audit = audit;
		this.notifications = notifications;
		this.details = details;
	}

	public record InquiryRequest(@NotBlank String billerCode, @NotBlank String serviceCode,
			@NotNull Map<@NotBlank String, @NotNull String> customerInputs, UUID customerAccountId) {
		@JsonAnySetter
		public void rejectUnknown(String name, Object value) {
			throw new IllegalArgumentException("Unknown field: " + name);
		}
	}

	public record PayRequest(@NotNull UUID quoteId, @NotBlank String billerCode,
			@NotBlank String serviceCode, @NotNull Map<@NotBlank String, @NotNull String> customerInputs,
			UUID customerAccountId) {
		@JsonAnySetter
		public void rejectUnknown(String name, Object value) {
			throw new IllegalArgumentException("Unknown field: " + name);
		}
	}

	@PostMapping("/inquiries")
	@ResponseStatus(HttpStatus.CREATED)
	public QuoteSnapshot inquire(Authentication auth, @Valid @RequestBody InquiryRequest request) {
		Actor actor = actor(auth);
		UUID customer = customer(actor, request.customerAccountId());
		return inquiry.inquire(new InquiryCommand(customer, actor.agentId(), request.billerCode(),
				request.serviceCode(), request.customerInputs()));
	}

	@PostMapping
	@ResponseStatus(HttpStatus.CREATED)
	public PaymentInitiationResult pay(Authentication auth, @RequestHeader("Idempotency-Key") String key,
			@Valid @RequestBody PayRequest request) {
		Actor actor = actor(auth);
		UUID customer = customer(actor, request.customerAccountId());
		return initiation.initiate(new PaymentInitiationCommand(customer, actor.agentId(), request.quoteId(),
				request.billerCode(), request.serviceCode(), request.customerInputs(), key));
	}

	@GetMapping("/{paymentId}")
	public PaymentStatusView status(Authentication auth, @PathVariable UUID paymentId) {
		Actor actor = actor(auth);
		if (actor.role().equals("SUPPORT") || actor.role().equals("ADMIN")) {
			throw new AccessDeniedException("Use audited support search");
		}
		access.requireAccess(paymentId, actor.id(), actor.role());
		return queries.findById(paymentId).orElseThrow(PaymentNotFoundException::new);
	}

	@GetMapping("/search")
	public SupportSearchView search(Authentication auth, @RequestParam String reference) {
		Actor actor = actor(auth);
		if (!actor.role().equals("SUPPORT") && !actor.role().equals("ADMIN")) {
			throw new AccessDeniedException("Support access required");
		}
		AuditPort auditPort = audit.getIfAvailable();
		if (auditPort == null) {
			throw new ResponseStatusException(HttpStatus.SERVICE_UNAVAILABLE, "Audit integration unavailable");
		}
		PaymentStatusView payment = queries.findByReference(reference).orElseThrow(PaymentNotFoundException::new);
		auditPort.record(new AuditRecordCommand(actor.id(), payment.paymentId(), "PAYMENT_SUPPORT_SEARCH",
				"Support payment lookup", Instant.now(), UUID.randomUUID().toString()));
		PaymentSupportDetails financialDetails = details.findByPaymentId(payment.paymentId())
				.orElseThrow(() -> new ResponseStatusException(HttpStatus.SERVICE_UNAVAILABLE,
						"Payment details unavailable"));
		var delivery = notifications.findByPaymentId(payment.paymentId()).stream()
				.map(row -> new NotificationView(row.channel(), row.status(), row.createdAt())).toList();
		return new SupportSearchView(payment, financialDetails, delivery);
	}

	public record SupportSearchView(PaymentStatusView payment, PaymentSupportDetails details,
			List<NotificationView> notifications) {
		public SupportSearchView {
			notifications = List.copyOf(notifications);
		}
	}

	public record NotificationView(NotificationChannel channel, NotificationDeliveryStatus status,
			Instant createdAt) {
	}

	private UUID customer(Actor actor, UUID requested) {
		if (actor.role().equals("CUSTOMER") && (requested == null || requested.equals(actor.id()))) {
			return actor.id();
		}
		if (actor.role().equals("AGENT") && requested != null) {
			return requested;
		}
		throw new AccessDeniedException("Customer or agent access required");
	}

	private Actor actor(Authentication auth) {
		if (auth == null || !(auth.getPrincipal() instanceof Jwt jwt)) {
			throw new AccessDeniedException("Authentication required");
		}
		UUID id;
		try {
			id = UUID.fromString(jwt.getSubject());
		} catch (IllegalArgumentException | NullPointerException invalid) {
			throw new AccessDeniedException("Invalid account identity");
		}
		for (String role : new String[] {"SUPPORT", "ADMIN", "AGENT", "CUSTOMER"}) {
			if (auth.getAuthorities().stream().anyMatch(a -> a.getAuthority().equals("ROLE_" + role))) {
				return new Actor(id, role);
			}
		}
		throw new AccessDeniedException("Payment role required");
	}

	private record Actor(UUID id, String role) {
		UUID agentId() {
			return role.equals("AGENT") ? id : null;
		}
	}
}
