package com.paylink.biller.integration.callback;

import com.paylink.biller.integration.ProviderOutcomeType;
import com.paylink.biller.integration.resolution.PaymentEvidence;
import com.paylink.biller.integration.resolution.PaymentResolution;
import com.paylink.biller.integration.resolution.PaymentResolutionPort;
import com.paylink.biller.integration.resolution.ResolutionSource;
import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.util.Locale;
import java.util.Optional;
import java.util.Objects;

import org.springframework.beans.factory.ObjectProvider;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

@Service
public class TopUpNetCallbackService {

	private static final Logger LOGGER = LoggerFactory.getLogger(TopUpNetCallbackService.class);
	private static final Duration REPLAY_WINDOW = Duration.ofMinutes(5);

	private final BillerCallbackEventRepository callbackRepository;
	private final ObjectProvider<PaymentResolutionPort> paymentResolutionProvider;
	private final CallbackSignatureVerifier signatureVerifier;
	private final Clock clock;
	private final String signingSecret;

	public TopUpNetCallbackService(
			BillerCallbackEventRepository callbackRepository,
			ObjectProvider<PaymentResolutionPort> paymentResolutionProvider,
			@Value("${paylink.billers.topupnet.callback-secret:}") String signingSecret,
			Clock clock) {
		this.callbackRepository = callbackRepository;
		this.paymentResolutionProvider = paymentResolutionProvider;
		this.signatureVerifier = new CallbackSignatureVerifier();
		this.clock = clock;
		this.signingSecret = signingSecret;
	}

	@Transactional
	public CallbackAcceptance accept(TopUpNetCallbackRequest request, String signature) {
		Objects.requireNonNull(request, "request must not be null");
		Instant callbackTime = Instant.ofEpochMilli(request.timestamp());
		Instant now = clock.instant();
		if (callbackTime.isBefore(now.minus(REPLAY_WINDOW))
				|| callbackTime.isAfter(now.plus(REPLAY_WINDOW))) {
			LOGGER.warn("Rejected TopUpNet callback event {} outside the replay window", request.eventId());
			throw new CallbackReplayException();
		}
		if (!signatureVerifier.isValid(request, signature, signingSecret)) {
			LOGGER.warn("Rejected TopUpNet callback event {} with an invalid signature", request.eventId());
			throw new CallbackAuthenticationException();
		}

		PaymentResolutionPort paymentResolution = paymentResolutionProvider.getIfAvailable();
		if (paymentResolution == null) {
			throw new PaymentResolutionUnavailableException();
		}
		Optional<PaymentEvidence> paymentEvidence =
				paymentResolution.findByReference(request.paymentReference());
		boolean referenceFound = paymentEvidence.isPresent();
		boolean inserted = callbackRepository.insertIfAbsent(
				request.eventId(),
				request.paymentReference(),
				request.status(),
				request.amount(),
				now);
		if (!inserted) {
			LOGGER.info("Ignored duplicate TopUpNet callback event {}", request.eventId());
			return new CallbackAcceptance(true, referenceFound);
		}
		if (!referenceFound) {
			LOGGER.warn(
					"Received TopUpNet callback event {} for an unknown payment reference",
					request.eventId());
			return new CallbackAcceptance(false, false);
		}

		ProviderOutcomeType outcome = switch (request.status().trim().toUpperCase(Locale.ROOT)) {
			case "SUCCESS", "COMPLETED" -> ProviderOutcomeType.COMPLETED;
			case "FAILED", "REFUSED", "DECLINED", "NOT_RECEIVED" -> ProviderOutcomeType.FAILED;
			default -> throw new IllegalArgumentException("Callback status is not a definitive outcome");
		};
		paymentResolution.resolve(new PaymentResolution(
				request.eventId(),
				request.paymentReference(),
				outcome,
				request.amount().setScale(2),
				ResolutionSource.CALLBACK,
				request.message()));
		return new CallbackAcceptance(false, true);
	}
}
