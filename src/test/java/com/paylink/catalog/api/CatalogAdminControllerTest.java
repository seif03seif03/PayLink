package com.paylink.catalog.api;

import static org.mockito.BDDMockito.given;
import static org.mockito.Mockito.verify;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.user;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.paylink.catalog.application.CatalogManagementService;
import java.util.UUID;

import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.webmvc.test.autoconfigure.WebMvcTest;
import org.springframework.context.annotation.Import;
import org.springframework.http.MediaType;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.MockMvc;

import com.paylink.config.SecurityConfiguration;

@WebMvcTest(CatalogAdminController.class)
@Import(SecurityConfiguration.class)
class CatalogAdminControllerTest {

	@Autowired
	private MockMvc mockMvc;

	@MockitoBean
	private CatalogManagementService catalogManagementService;

	@Test
	void deniesAnonymousAdminRequests() throws Exception {
		mockMvc.perform(post("/api/admin/catalog/billers")
						.contentType(MediaType.APPLICATION_JSON)
						.content("{\"code\":\"POWER\",\"name\":\"Power\"}"))
				.andExpect(status().isUnauthorized());
	}

	@Test
	void deniesAuthenticatedNonAdminRequests() throws Exception {
		mockMvc.perform(post("/api/admin/catalog/billers")
						.with(user("customer").roles("CUSTOMER"))
						.contentType(MediaType.APPLICATION_JSON)
						.content("{\"code\":\"POWER\",\"name\":\"Power\"}"))
				.andExpect(status().isForbidden());
	}

	@Test
	void allowsAdminToCreateBiller() throws Exception {
		UUID billerId = UUID.randomUUID();
		given(catalogManagementService.createBiller("admin", "POWER", "Power"))
				.willReturn(billerId);

		mockMvc.perform(post("/api/admin/catalog/billers")
						.with(user("admin").roles("ADMIN"))
						.contentType(MediaType.APPLICATION_JSON)
						.content("{\"code\":\"POWER\",\"name\":\"Power\"}"))
				.andExpect(status().isCreated());

		verify(catalogManagementService).createBiller("admin", "POWER", "Power");
	}
}
