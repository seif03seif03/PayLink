package com.paylink.config;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

import org.junit.jupiter.api.Test;
import org.springframework.mock.web.MockHttpServletRequest;
import org.springframework.mock.web.MockHttpServletResponse;

class PaymentPerformanceTimingFilterTests {
	private final PaymentPerformanceTimingFilter filter = new PaymentPerformanceTimingFilter();

	@Test
	void measuresPaymentRequestAndPreservesItsResponse() throws Exception {
		var request = new MockHttpServletRequest("POST", "/api/payments");
		var response = new MockHttpServletResponse();
		filter.doFilter(request, response, (req, res) -> {
			((jakarta.servlet.http.HttpServletResponse) res).setStatus(201);
			res.getWriter().write("response");
		});
		assertEquals(201, response.getStatus());
		assertEquals("response", response.getContentAsString());
		assertTrue(response.getHeader("Server-Timing").matches("paylink;dur=[0-9]+\\.[0-9]{3}"));
	}

	@Test
	void skipsOtherRoutes() throws Exception {
		var request = new MockHttpServletRequest("GET", "/api/payments/123");
		var response = new MockHttpServletResponse();
		filter.doFilter(request, response, (req, res) -> res.getWriter().write("ok"));
		assertEquals("ok", response.getContentAsString());
		assertNull(response.getHeader("Server-Timing"));
	}
}
