package com.paylink.catalog.api;

import com.paylink.catalog.application.CatalogNotFoundException;
import com.paylink.catalog.application.DuplicateCatalogCodeException;
import java.util.Map;

import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.MethodArgumentNotValidException;
import org.springframework.web.bind.annotation.ExceptionHandler;
import org.springframework.web.bind.annotation.RestControllerAdvice;

@RestControllerAdvice
public class CatalogExceptionHandler {

	@ExceptionHandler(CatalogNotFoundException.class)
	public ResponseEntity<Map<String, String>> handleNotFound(CatalogNotFoundException exception) {
		return ResponseEntity.status(HttpStatus.NOT_FOUND)
				.body(Map.of("error", exception.getMessage()));
	}

	@ExceptionHandler({DuplicateCatalogCodeException.class, DataIntegrityViolationException.class})
	public ResponseEntity<Map<String, String>> handleConflict(RuntimeException exception) {
		return ResponseEntity.status(HttpStatus.CONFLICT)
				.body(Map.of("error", "Catalog entry conflicts with an existing record"));
	}

	@ExceptionHandler({IllegalArgumentException.class, MethodArgumentNotValidException.class})
	public ResponseEntity<Map<String, String>> handleInvalidRequest(Exception exception) {
		return ResponseEntity.badRequest().body(Map.of("error", exception.getMessage()));
	}
}
