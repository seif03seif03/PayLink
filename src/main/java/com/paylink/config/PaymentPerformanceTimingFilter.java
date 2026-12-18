package com.paylink.config;

import java.io.IOException;
import java.util.Locale;

import jakarta.servlet.FilterChain;
import jakarta.servlet.ServletException;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.core.Ordered;
import org.springframework.core.annotation.Order;
import org.springframework.stereotype.Component;
import org.springframework.web.filter.OncePerRequestFilter;
import org.springframework.web.util.ContentCachingResponseWrapper;

/** Optional benchmark instrumentation for the local payment-creation response boundary. */
@Component
@Order(Ordered.HIGHEST_PRECEDENCE)
@ConditionalOnProperty(name = "paylink.performance.timing.enabled", havingValue = "true")
public class PaymentPerformanceTimingFilter extends OncePerRequestFilter {
	@Override
	protected boolean shouldNotFilter(HttpServletRequest request) {
		return !"POST".equals(request.getMethod()) || !"/api/payments".equals(request.getRequestURI());
	}

	@Override
	protected void doFilterInternal(HttpServletRequest request, HttpServletResponse response, FilterChain chain)
			throws ServletException, IOException {
		long start = System.nanoTime();
		var buffered = new ContentCachingResponseWrapper(response);
		try {
			chain.doFilter(request, buffered);
		} finally {
			double elapsedMillis = (System.nanoTime() - start) / 1_000_000.0;
			buffered.setHeader("Server-Timing", String.format(Locale.ROOT, "paylink;dur=%.3f", elapsedMillis));
			buffered.copyBodyToResponse();
		}
	}
}
