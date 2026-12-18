package com.paylink.fees.api;

import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.jwt;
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

import com.paylink.fees.application.AuditedFeeAdministrationService;
import com.paylink.config.SecurityConfiguration;

@WebMvcTest(FeeAdministrationController.class)
@Import(SecurityConfiguration.class)
class FeeAdministrationControllerTests {
	@Autowired MockMvc mvc;
	@MockitoBean AuditedFeeAdministrationService configurations;

	private static final String BODY = """
			{"serviceId":"%s","billerId":"%s","ruleType":"FIXED","fixedAmount":2.50,
			"activeFrom":"2099-01-01T00:00:00Z","activeUntil":"2100-01-01T00:00:00Z"}
			""".formatted(UUID.randomUUID(), UUID.randomUUID());

	@Test
	void anonymousAndNonAdminCannotChangeConfiguration() throws Exception {
		mvc.perform(post("/api/admin/fees").contentType(MediaType.APPLICATION_JSON).content(BODY))
				.andExpect(status().isUnauthorized());
		mvc.perform(post("/api/admin/fees").contentType(MediaType.APPLICATION_JSON).content(BODY)
				.with(jwt().jwt(token -> token.subject(UUID.randomUUID().toString()))
						.authorities(new SimpleGrantedAuthority("ROLE_CUSTOMER"))))
				.andExpect(status().isForbidden());
		verify(configurations, never()).replaceFee(any(), any());
	}

	@Test
	void adminCanRequestAnAuditedConfigurationChange() throws Exception {
		mvc.perform(post("/api/admin/fees").contentType(MediaType.APPLICATION_JSON).content(BODY)
				.with(jwt().jwt(token -> token.subject(UUID.randomUUID().toString()))
						.authorities(new SimpleGrantedAuthority("ROLE_ADMIN"))))
				.andExpect(status().isOk());
		verify(configurations).replaceFee(any(), any());
	}

	@Test
	void invalidFeeLimitAndPromotionAreRejected() throws Exception {
		String[] paths = {"fees", "limits", "promotions"};
		String[] bodies = {
				BODY.replace("\"fixedAmount\":2.50", "\"fixedAmount\":-2.50"),
				"""
				{"verificationLevel":"BASIC","dailyLimit":100,"minimumPayment":20,
				"maximumPayment":10,"activeFrom":"2099-01-01T00:00:00Z",
				"activeUntil":"2100-01-01T00:00:00Z"}
				""",
				"""
				{"billerId":"%s","startsAt":"2100-01-01T00:00:00Z","endsAt":"2099-01-01T00:00:00Z"}
				""".formatted(UUID.randomUUID())};
		for (int i = 0; i < paths.length; i++) {
			mvc.perform(post("/api/admin/" + paths[i]).contentType(MediaType.APPLICATION_JSON).content(bodies[i])
					.with(jwt().jwt(token -> token.subject(UUID.randomUUID().toString()))
							.authorities(new SimpleGrantedAuthority("ROLE_ADMIN"))))
					.andExpect(status().isBadRequest());
		}
	}
}
