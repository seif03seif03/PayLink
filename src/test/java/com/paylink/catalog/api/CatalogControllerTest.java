package com.paylink.catalog.api;

import static org.mockito.BDDMockito.given;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.paylink.catalog.application.CatalogApplicationService;
import java.util.List;
import java.util.UUID;

import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.webmvc.test.autoconfigure.WebMvcTest;
import org.springframework.context.annotation.Import;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.MockMvc;

import com.paylink.config.SecurityConfiguration;

@WebMvcTest(CatalogController.class)
@Import(SecurityConfiguration.class)
class CatalogControllerTest {

	@Autowired
	private MockMvc mockMvc;

	@MockitoBean
	private CatalogApplicationService catalogService;

	@Test
	void listsOnlyTheActiveCatalogSuppliedByTheApplicationService() throws Exception {
		UUID billerId = UUID.randomUUID();
		given(catalogService.listAvailableBillers())
				.willReturn(List.of(new BillerView(billerId, "POWER", "Power", List.of())));

		mockMvc.perform(get("/api/catalog/billers"))
				.andExpect(status().isOk())
				.andExpect(jsonPath("$[0].id").value(billerId.toString()))
				.andExpect(jsonPath("$[0].code").value("POWER"));
	}
}
