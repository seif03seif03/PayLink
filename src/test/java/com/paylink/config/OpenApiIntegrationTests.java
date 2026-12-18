package com.paylink.config;

import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import java.util.Locale;
import java.util.Map;
import java.util.Set;

import com.jayway.jsonpath.JsonPath;
import com.paylink.PaylinkTestPorts;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.beans.factory.annotation.Qualifier;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.context.annotation.Import;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.web.bind.annotation.RequestMethod;
import org.springframework.web.servlet.mvc.method.annotation.RequestMappingHandlerMapping;

@SpringBootTest
@AutoConfigureMockMvc
@Import(PaylinkTestPorts.class)
class OpenApiIntegrationTests {
	@Autowired MockMvc mvc;
	@Autowired @Qualifier("requestMappingHandlerMapping") RequestMappingHandlerMapping mappings;

	@Test
	void exposesEveryApiRouteWithCorrectAuthenticationSchemes() throws Exception {
		String json = mvc.perform(get("/v3/api-docs")).andExpect(status().isOk())
				.andReturn().getResponse().getContentAsString();
		Map<String, Object> paths = JsonPath.read(json, "$.paths");
		int count = 0;
		for (var mapping : mappings.getHandlerMethods().keySet()) {
			for (String path : mapping.getPatternValues()) {
				if (!path.startsWith("/api/")) { continue; }
				for (RequestMethod method : mapping.getMethodsCondition().getMethods()) {
					@SuppressWarnings("unchecked")
					Map<String, Object> documented = (Map<String, Object>) paths.get(path);
					assertTrue(documented != null && documented.containsKey(method.name().toLowerCase(Locale.ROOT)),
							() -> "Missing OpenAPI operation " + method + " " + path);
					count++;
				}
			}
		}
		assertTrue(count >= 20, "The brief requires at least 20 documented endpoints");
		String bearer = JsonPath.read(json, "$.components.securitySchemes.bearerAuth.scheme");
		assertTrue("bearer".equals(bearer));
		String signature = JsonPath.read(json, "$.components.securitySchemes.topUpNetSignature.name");
		assertTrue("X-TopUpNet-Signature".equals(signature));
		assertTrue(JsonPath.read(json, "$.paths['/api/payments'].post.security").toString().contains("bearerAuth"));
		assertTrue(JsonPath.read(json, "$.paths['/api/callbacks/topupnet'].post.security")
				.toString().contains("topUpNetSignature"));
		@SuppressWarnings("unchecked")
		Map<String, Object> accountPost = (Map<String, Object>) ((Map<?, ?>) paths.get("/api/accounts")).get("post");
		assertFalse(accountPost.containsKey("security"));
		assertTrue(JsonPath.read(json, "$.paths['/api/accounts'].post.responses['201']") != null);
		assertTrue(JsonPath.read(json, "$.paths['/api/admin/catalog/billers'].post.responses['201']") != null);
		assertTrue(JsonPath.read(json, "$.paths['/api/admin/catalog/billers/{billerId}'].put.responses['204']") != null);
		assertTrue(JsonPath.read(json, "$.paths['/api/callbacks/topupnet'].post.responses['202']") != null);
		assertTrue(JsonPath.read(json, "$.paths['/api/callbacks/topupnet'].post.responses['404']") != null);
		assertTrue(JsonPath.read(json, "$.paths['/api/payments/search'].get.description").toString()
				.contains("SUPPORT or ADMIN"));
		@SuppressWarnings("unchecked")
		Set<String> paymentParameters = Set.copyOf(JsonPath.read(json,
				"$.paths['/api/payments'].post.parameters[*].name"));
		assertTrue(paymentParameters.contains("Idempotency-Key"));
		assertFalse(paymentParameters.contains("auth"));
		java.util.List<String> parameterNames = JsonPath.read(json, "$..parameters[*].name");
		assertFalse(parameterNames.contains("jwt"));
		assertFalse(parameterNames.contains("authentication"));
		assertTrue(JsonPath.read(json, "$.paths['/api/payments/wallet/card-topups'].post.description")
				.toString().contains("SIMULATED_APPROVED"));
	}

	@Test
	void swaggerUiIsServed() throws Exception {
		mvc.perform(get("/swagger-ui/index.html")).andExpect(status().isOk());
		mvc.perform(get("/swagger-ui/swagger-ui-bundle.js")).andExpect(status().isOk());
		mvc.perform(get("/v3/api-docs.yaml")).andExpect(status().isOk());
	}
}
