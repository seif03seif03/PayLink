package com.paylink.biller.integration.callback;

import java.util.Map;

import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.ExceptionHandler;
import org.springframework.web.bind.annotation.RestControllerAdvice;

@RestControllerAdvice
public class CallbackExceptionHandler {

	@ExceptionHandler(CallbackAuthenticationException.class)
	public ResponseEntity<Map<String, String>> handleAuthentication() {
		return ResponseEntity.status(HttpStatus.UNAUTHORIZED)
				.body(Map.of("error", "Callback authentication failed"));
	}

	@ExceptionHandler(CallbackReplayException.class)
	public ResponseEntity<Map<String, String>> handleReplay() {
		return ResponseEntity.badRequest().body(Map.of("error", "Callback timestamp is outside the permitted window"));
	}

	@ExceptionHandler(PaymentResolutionUnavailableException.class)
	public ResponseEntity<Map<String, String>> handleUnavailable() {
		return ResponseEntity.status(HttpStatus.SERVICE_UNAVAILABLE)
				.body(Map.of("error", "Payment resolution is not available"));
	}

	@ExceptionHandler(IllegalArgumentException.class)
	public ResponseEntity<Map<String, String>> handleInvalid(IllegalArgumentException exception) {
		return ResponseEntity.badRequest().body(Map.of("error", exception.getMessage()));
	}
}
