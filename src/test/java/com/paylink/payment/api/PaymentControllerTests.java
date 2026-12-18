package com.paylink.payment.api;

import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.jwt;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import java.util.UUID;

import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.webmvc.test.autoconfigure.WebMvcTest;
import org.springframework.context.annotation.Import;
import org.springframework.http.MediaType;
import org.springframework.security.core.authority.SimpleGrantedAuthority;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.MockMvc;

import com.paylink.payment.application.BillInquiryService;
import com.paylink.payment.application.PaymentAccessService;
import com.paylink.payment.application.PaymentInitiationService;
import com.paylink.payment.application.PaymentNotFoundException;
import com.paylink.payment.application.PaymentQueryService;
import com.paylink.payment.application.PaymentSupportDetailsRepository;
import com.paylink.notification.application.NotificationStore;

@WebMvcTest(PaymentController.class)
@Import(PaymentApiSecurity.class)
class PaymentControllerTests {
	@Autowired MockMvc mvc;
	@MockitoBean BillInquiryService inquiry;
	@MockitoBean PaymentInitiationService initiation;
	@MockitoBean PaymentQueryService queries;
	@MockitoBean PaymentAccessService access;
	@MockitoBean NotificationStore notifications;
	@MockitoBean PaymentSupportDetailsRepository details;

	@Test
	void anonymousRequestsAreRejected() throws Exception {
		mvc.perform(get("/api/payments/" + UUID.randomUUID())).andExpect(status().isUnauthorized());
	}

	@Test
	void customersCannotSearchAsSupport() throws Exception {
		mvc.perform(get("/api/payments/search").param("reference", "PAY-1")
				.with(jwt().jwt(token -> token.subject(UUID.randomUUID().toString()))
						.authorities(new SimpleGrantedAuthority("ROLE_CUSTOMER"))))
				.andExpect(status().isForbidden());
		verify(queries, never()).findByReference(any());
	}

	@Test
	void supportSearchFailsClosedWithoutAuditIntegration() throws Exception {
		mvc.perform(get("/api/payments/search").param("reference", "PAY-1")
				.with(jwt().jwt(token -> token.subject(UUID.randomUUID().toString()))
						.authorities(new SimpleGrantedAuthority("ROLE_SUPPORT"))))
				.andExpect(status().isServiceUnavailable());
		verify(queries, never()).findByReference(any());
	}

	@Test
	void nullCustomerInputIsRejected() throws Exception {
		String body = """
				{"billerCode":"B","serviceCode":"S","customerInputs":{"meter":null}}
				""";
		mvc.perform(post("/api/payments/inquiries").contentType(MediaType.APPLICATION_JSON).content(body)
				.with(jwt().jwt(token -> token.subject(UUID.randomUUID().toString()))
						.authorities(new SimpleGrantedAuthority("ROLE_CUSTOMER"))))
				.andExpect(status().isBadRequest());
		verify(inquiry, never()).inquire(any());
	}

	@Test
	void supportCannotBypassSearchAuditByUsingStatusEndpoint() throws Exception {
		mvc.perform(get("/api/payments/" + UUID.randomUUID())
				.with(jwt().jwt(token -> token.subject(UUID.randomUUID().toString()))
						.authorities(new SimpleGrantedAuthority("ROLE_SUPPORT"))))
				.andExpect(status().isForbidden());
		verify(queries, never()).findById(any());
	}

	@Test
	void customerCannotInquireForAnotherAccount() throws Exception {
		String body = """
				{"billerCode":"B","serviceCode":"S","customerInputs":{},"customerAccountId":"%s"}
				""".formatted(UUID.randomUUID());
		mvc.perform(post("/api/payments/inquiries").contentType(MediaType.APPLICATION_JSON).content(body)
				.with(jwt().jwt(token -> token.subject(UUID.randomUUID().toString()))
						.authorities(new SimpleGrantedAuthority("ROLE_CUSTOMER"))))
				.andExpect(status().isForbidden());
		verify(inquiry, never()).inquire(any());
	}

	@Test
	void crossAccountStatusIsNotExposed() throws Exception {
		UUID user = UUID.randomUUID();
		UUID payment = UUID.randomUUID();
		when(access.requireAccess(payment, user, "CUSTOMER")).thenThrow(new PaymentNotFoundException());
		mvc.perform(get("/api/payments/" + payment)
				.with(jwt().jwt(token -> token.subject(user.toString()))
						.authorities(new SimpleGrantedAuthority("ROLE_CUSTOMER"))))
				.andExpect(status().isNotFound());
		verify(queries, never()).findById(any());
	}

	@Test
	void clientCannotSubmitAnAuthoritativeAmount() throws Exception {
		String body = """
				{"quoteId":"%s","billerCode":"B","serviceCode":"S",
				"customerInputs":{"meter":"123"},"amount":1}
				""".formatted(UUID.randomUUID());
		mvc.perform(post("/api/payments").header("Idempotency-Key", "one")
				.contentType(MediaType.APPLICATION_JSON).content(body)
				.with(jwt().jwt(token -> token.subject(UUID.randomUUID().toString()))
						.authorities(new SimpleGrantedAuthority("ROLE_CUSTOMER"))))
				.andExpect(status().isBadRequest());
		verify(initiation, never()).initiate(any());
	}
}
