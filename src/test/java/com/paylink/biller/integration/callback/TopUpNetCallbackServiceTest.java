package com.paylink.biller.integration.callback;

import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import com.paylink.biller.integration.resolution.PaymentEvidence;
import com.paylink.biller.integration.resolution.PaymentResolution;
import com.paylink.biller.integration.resolution.PaymentResolutionPort;
import java.math.BigDecimal;
import java.nio.charset.StandardCharsets;
import java.time.Clock;
import java.time.Instant;
import java.time.ZoneOffset;
import java.util.Optional;
import javax.crypto.Mac;
import javax.crypto.spec.SecretKeySpec;

import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.ObjectProvider;

class TopUpNetCallbackServiceTest {

	private static final String SECRET = "topupnet-test-secret";
	private static final Instant NOW = Instant.parse("2026-12-11T12:00:00Z");
	private final BillerCallbackEventRepository callbackRepository =
			mock(BillerCallbackEventRepository.class);
	@SuppressWarnings("unchecked")
	private final ObjectProvider<PaymentResolutionPort> portProvider =
			(ObjectProvider<PaymentResolutionPort>) mock(ObjectProvider.class);
	private final PaymentResolutionPort paymentPort = mock(PaymentResolutionPort.class);
	private final TopUpNetCallbackService service = new TopUpNetCallbackService(
			callbackRepository,
			portProvider,
			SECRET,
			Clock.fixed(NOW, ZoneOffset.UTC));

	@Test
	void authenticatedCallbackResolvesOnceAndIgnoresDuplicateEventId() throws Exception {
		TopUpNetCallbackRequest request = request();
		String signature = signature(request);
		when(portProvider.getIfAvailable()).thenReturn(paymentPort);
		when(paymentPort.findByReference("pay-1")).thenReturn(Optional.of(
				new PaymentEvidence("pay-1", "TOPUPNET", "UNKNOWN", new BigDecimal("10.00"))));
		when(callbackRepository.insertIfAbsent(
				eq("event-1"),
				eq("pay-1"),
				eq("SUCCESS"),
				eq(new BigDecimal("10.00")),
				eq(NOW)))
				.thenReturn(true, false);

		CallbackAcceptance first = service.accept(request, signature);
		CallbackAcceptance duplicate = service.accept(request, signature);

		assertFalse(first.duplicate());
		assertTrue(duplicate.duplicate());
		verify(paymentPort).resolve(any(PaymentResolution.class));
	}

	@Test
	void invalidSignatureIsRejectedBeforePersistenceOrResolution() {
		when(portProvider.getIfAvailable()).thenReturn(paymentPort);

		org.junit.jupiter.api.Assertions.assertThrows(
				CallbackAuthenticationException.class,
				() -> service.accept(request(), "bad-signature"));

		verify(callbackRepository, never()).insertIfAbsent(
				any(),
				any(),
				any(),
				any(),
				any());
		verify(paymentPort, never()).resolve(any());
	}

	private TopUpNetCallbackRequest request() {
		return new TopUpNetCallbackRequest(
				"event-1",
				"pay-1",
				"SUCCESS",
				new BigDecimal("10.00"),
				"settled",
				NOW.toEpochMilli());
	}

	private String signature(TopUpNetCallbackRequest request) throws Exception {
		String canonical = request.eventId() + "\n"
				+ request.paymentReference() + "\n"
				+ request.status().trim().toUpperCase(java.util.Locale.ROOT) + "\n"
				+ request.amount().setScale(2).toPlainString() + "\n"
				+ request.timestamp();
		Mac mac = Mac.getInstance("HmacSHA256");
		mac.init(new SecretKeySpec(SECRET.getBytes(StandardCharsets.UTF_8), "HmacSHA256"));
		return java.util.HexFormat.of().formatHex(
				mac.doFinal(canonical.getBytes(StandardCharsets.UTF_8)));
	}
}
