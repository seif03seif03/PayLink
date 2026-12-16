package com.paylink.biller.reconciliation;

import java.util.Map;

import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.ExceptionHandler;
import org.springframework.web.bind.annotation.RestControllerAdvice;

@RestControllerAdvice
public class ReconciliationExceptionHandler {

	@ExceptionHandler(MalformedSettlementFileException.class)
	public ResponseEntity<Map<String, String>> handleMalformedFile(
			MalformedSettlementFileException exception) {
		return ResponseEntity.badRequest().body(Map.of("error", exception.getMessage()));
	}

	@ExceptionHandler(DuplicateSettlementFileException.class)
	public ResponseEntity<Map<String, String>> handleDuplicateFile() {
		return ResponseEntity.status(HttpStatus.CONFLICT)
				.body(Map.of("error", "Settlement file was already processed"));
	}

	@ExceptionHandler(ReconciliationNotFoundException.class)
	public ResponseEntity<Map<String, String>> handleNotFound(
			ReconciliationNotFoundException exception) {
		return ResponseEntity.status(HttpStatus.NOT_FOUND)
				.body(Map.of("error", exception.getMessage()));
	}

	@ExceptionHandler(DataIntegrityViolationException.class)
	public ResponseEntity<Map<String, String>> handleStorageFailure() {
		return ResponseEntity.status(HttpStatus.CONFLICT)
				.body(Map.of("error", "Settlement batch conflicts with stored reconciliation data"));
	}
}
