package com.paylink.payment;

import java.util.Map;

import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.ExceptionHandler;
import org.springframework.web.bind.annotation.RestControllerAdvice;

@RestControllerAdvice(assignableTypes = PaymentController.class)
public class PaymentExceptionHandler {

	@ExceptionHandler(InsufficientFundsException.class)
	ResponseEntity<Map<String, String>> insufficientFunds(InsufficientFundsException exception) {
		return ResponseEntity.unprocessableEntity().body(Map.of("error", exception.getMessage()));
	}

	@ExceptionHandler(IdempotencyConflictException.class)
	ResponseEntity<Map<String, String>> idempotencyConflict(IdempotencyConflictException exception) {
		return ResponseEntity.status(HttpStatus.CONFLICT).body(Map.of("error", exception.getMessage()));
	}

	@ExceptionHandler(IllegalArgumentException.class)
	ResponseEntity<Map<String, String>> invalidRequest(IllegalArgumentException exception) {
		return ResponseEntity.badRequest().body(Map.of("error", exception.getMessage()));
	}

	@ExceptionHandler(ExistingPaymentException.class)
	ResponseEntity<PaymentReceipt> existingPayment(ExistingPaymentException exception) {
		return ResponseEntity.ok(exception.receipt());
	}
}
