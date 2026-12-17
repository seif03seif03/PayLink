package com.paylink.payment.api;

import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.doThrow;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.jwt;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import java.time.Instant;
import java.math.BigDecimal;
import java.util.List;
import java.util.Optional;
import java.util.UUID;
import java.util.Date;

import com.nimbusds.jose.JWSAlgorithm;
import com.nimbusds.jose.JWSHeader;
import com.nimbusds.jose.crypto.MACSigner;
import com.nimbusds.jwt.JWTClaimsSet;
import com.nimbusds.jwt.SignedJWT;
import jakarta.servlet.ServletException;

import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.webmvc.test.autoconfigure.WebMvcTest;
import org.springframework.context.annotation.Import;
import org.springframework.security.core.authority.SimpleGrantedAuthority;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.MockMvc;

import com.paylink.contracts.audit.AuditPort;
import com.paylink.contracts.common.Money;
import com.paylink.contracts.notification.NotificationChannel;
import com.paylink.contracts.payment.PaymentStatus;
import com.paylink.notification.application.NotificationDeliveryStatus;
import com.paylink.notification.application.NotificationStore;
import com.paylink.notification.application.StoredNotification;
import com.paylink.payment.application.BillInquiryService;
import com.paylink.payment.application.PaymentAccessService;
import com.paylink.payment.application.PaymentInitiationService;
import com.paylink.payment.application.PaymentQueryService;
import com.paylink.payment.application.PaymentStatusView;
import com.paylink.payment.application.PaymentSupportDetails;
import com.paylink.payment.application.PaymentSupportDetailsRepository;

@WebMvcTest(controllers = PaymentController.class,
		properties = "paylink.security.jwt-secret=01234567890123456789012345678901")
@Import(PaymentApiSecurity.class)
class PaymentSupportSearchTests {
	@Autowired MockMvc mvc;
	@MockitoBean BillInquiryService inquiry;
	@MockitoBean PaymentInitiationService initiation;
	@MockitoBean PaymentQueryService queries;
	@MockitoBean PaymentAccessService access;
	@MockitoBean NotificationStore notifications;
	@MockitoBean AuditPort audit;
	@MockitoBean PaymentSupportDetailsRepository details;

	@Test
	void auditedSearchReturnsDeliveryStatusWithoutMessagesOrRecipientDetails() throws Exception {
		UUID paymentId = UUID.randomUUID();
		UUID actorId = UUID.randomUUID();
		when(queries.findByReference("PAY-1")).thenReturn(Optional.of(
				new PaymentStatusView(paymentId, "PAY-1", PaymentStatus.COMPLETED, List.of())));
		when(details.findByPaymentId(paymentId)).thenReturn(Optional.of(new PaymentSupportDetails("B", "S",
				Money.of(new BigDecimal("100.00")), Money.of(new BigDecimal("2.50")),
				Money.of(new BigDecimal("102.50")))));
		when(notifications.findByPaymentId(paymentId)).thenReturn(List.of(new StoredNotification(
				UUID.randomUUID(), UUID.randomUUID(), UUID.randomUUID(), NotificationChannel.SMS,
				"TEMPLATE", "sensitive message", NotificationDeliveryStatus.DELIVERED, Instant.now(), List.of())));
		mvc.perform(get("/api/payments/search").param("reference", "PAY-1")
				.with(jwt().jwt(token -> token.subject(actorId.toString()))
						.authorities(new SimpleGrantedAuthority("ROLE_SUPPORT"))))
				.andExpect(status().isOk())
				.andExpect(jsonPath("$.payment.paymentReference").value("PAY-1"))
				.andExpect(jsonPath("$.details.billerCode").value("B"))
				.andExpect(jsonPath("$.details.totalAmount.amount").value(102.50))
				.andExpect(jsonPath("$.notifications[0].channel").value("SMS"))
				.andExpect(jsonPath("$.notifications[0].status").value("DELIVERED"))
				.andExpect(jsonPath("$.notifications[0].message").doesNotExist())
				.andExpect(jsonPath("$.notifications[0].recipientAccountId").doesNotExist());
		verify(audit).record(any());
	}

	@Test
	void auditFailurePreventsResponseAndNotificationRead() {
		UUID paymentId = UUID.randomUUID();
		when(queries.findByReference("PAY-1")).thenReturn(Optional.of(
				new PaymentStatusView(paymentId, "PAY-1", PaymentStatus.COMPLETED, List.of())));
		doThrow(new IllegalStateException("audit failed")).when(audit).record(any());
		assertThrows(ServletException.class, () -> mvc.perform(get("/api/payments/search")
				.param("reference", "PAY-1").with(jwt().jwt(token -> token.subject(UUID.randomUUID().toString()))
						.authorities(new SimpleGrantedAuthority("ROLE_SUPPORT")))));
		verify(notifications, never()).findByPaymentId(any());
	}

	@Test
	void verifiesRealBearerSignatures() throws Exception {
		UUID paymentId = UUID.randomUUID();
		UUID actor = UUID.randomUUID();
		when(queries.findById(paymentId)).thenReturn(Optional.of(
				new PaymentStatusView(paymentId, "PAY-2", PaymentStatus.INITIATED, List.of())));
		mvc.perform(get("/api/payments/" + paymentId)
				.header("Authorization", "Bearer " + signedToken(actor, "01234567890123456789012345678901")))
				.andExpect(status().isOk());
		mvc.perform(get("/api/payments/" + paymentId)
				.header("Authorization", "Bearer " + signedToken(actor, "different-secret-that-is-long-enough")))
				.andExpect(status().isUnauthorized());
	}

	private String signedToken(UUID subject, String secret) throws Exception {
		var claims = new JWTClaimsSet.Builder().subject(subject.toString()).claim("roles", List.of("CUSTOMER"))
				.expirationTime(Date.from(Instant.now().plusSeconds(300))).build();
		var token = new SignedJWT(new JWSHeader(JWSAlgorithm.HS256), claims);
		token.sign(new MACSigner(secret.getBytes(java.nio.charset.StandardCharsets.UTF_8)));
		return token.serialize();
	}
}
