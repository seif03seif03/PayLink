package com.paylink.payment.api;

import java.util.Map;

import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.ExceptionHandler;
import org.springframework.web.bind.annotation.RestControllerAdvice;

import com.paylink.contracts.payment.QuoteConsumptionException;
import com.paylink.payment.application.BillerInquiryUnavailableException;
import com.paylink.payment.application.IdempotencyConflictException;
import com.paylink.payment.application.PaymentNotFoundException;

@RestControllerAdvice(assignableTypes = PaymentController.class)
public class PaymentApiErrors {
	@ExceptionHandler(PaymentNotFoundException.class)
	ResponseEntity<Map<String, String>> notFound() {
		return ResponseEntity.status(HttpStatus.NOT_FOUND).body(Map.of("error", "Payment not found"));
	}

	@ExceptionHandler(IdempotencyConflictException.class)
	ResponseEntity<Map<String, String>> conflict() {
		return ResponseEntity.status(HttpStatus.CONFLICT).body(Map.of("error", "IDEMPOTENCY_KEY_CONFLICT"));
	}

	@ExceptionHandler(QuoteConsumptionException.class)
	ResponseEntity<Map<String, String>> invalidQuote(QuoteConsumptionException exception) {
		return ResponseEntity.status(HttpStatus.CONFLICT).body(Map.of("error", exception.getMessage()));
	}

	@ExceptionHandler(BillerInquiryUnavailableException.class)
	ResponseEntity<Map<String, String>> unavailable() {
		return ResponseEntity.status(HttpStatus.SERVICE_UNAVAILABLE).body(Map.of("error", "Biller unavailable"));
	}

	@ExceptionHandler(IllegalArgumentException.class)
	ResponseEntity<Map<String, String>> invalid() {
		return ResponseEntity.badRequest().body(Map.of("error", "Invalid request"));
	}
}
