package com.paylink.payment;

import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.jwt;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import java.util.UUID;

import com.paylink.payment.api.PaymentApiSecurity;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.webmvc.test.autoconfigure.WebMvcTest;
import org.springframework.context.annotation.Import;
import org.springframework.http.MediaType;
import org.springframework.security.core.authority.SimpleGrantedAuthority;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.MockMvc;

@WebMvcTest(PaymentController.class)
@Import(PaymentApiSecurity.class)
class WalletOperationsControllerTests {
	@Autowired private MockMvc mvc;
	@MockitoBean private PaymentProcessingService service;

	@Test
	void agentCashRemainsRestrictedToAgents() throws Exception {
		String body = "{\"customerId\":\"" + UUID.randomUUID() + "\",\"amount\":10}";
		mvc.perform(post("/api/payments/wallet/agent-cash").header("Idempotency-Key", "operation")
				.contentType(MediaType.APPLICATION_JSON).content(body)
				.with(jwt().jwt(token -> token.subject(UUID.randomUUID().toString()))
						.authorities(new SimpleGrantedAuthority("ROLE_CUSTOMER"))))
				.andExpect(status().isForbidden());
		verify(service, never()).transferAgentCash(any(), any(), any(), any());
		mvc.perform(post("/api/payments/wallet/agent-cash").header("Idempotency-Key", "operation")
				.contentType(MediaType.APPLICATION_JSON).content(body)
				.with(jwt().jwt(token -> token.subject(UUID.randomUUID().toString()))
						.authorities(new SimpleGrantedAuthority("ROLE_AGENT"))))
				.andExpect(status().isNoContent());
		verify(service).transferAgentCash(any(), any(), any(), any());
	}
}
