package com.paylink.account.api;

import java.util.Map;

import com.paylink.account.application.AccountNotFoundException;
import com.paylink.account.application.AccountStatusConflictException;
import com.paylink.account.application.ExistingVerificationRequestException;
import com.paylink.account.application.InvalidVerificationRequestException;
import com.paylink.account.application.VerificationRequestNotFoundException;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.ExceptionHandler;
import org.springframework.web.bind.annotation.RestControllerAdvice;

@RestControllerAdvice(assignableTypes = {AccountProfileController.class,
		CustomerVerificationController.class, AdminVerificationController.class,
		SupportAccountController.class})
public class AccountVerificationExceptionHandler {
	@ExceptionHandler({AccountNotFoundException.class, VerificationRequestNotFoundException.class})
	ResponseEntity<Map<String, String>> notFound(RuntimeException exception) {
		return ResponseEntity.status(HttpStatus.NOT_FOUND).body(Map.of("error", exception.getMessage()));
	}

	@ExceptionHandler({ExistingVerificationRequestException.class,
			InvalidVerificationRequestException.class, AccountStatusConflictException.class})
	ResponseEntity<Map<String, String>> conflict(RuntimeException exception) {
		return ResponseEntity.status(HttpStatus.CONFLICT).body(Map.of("error", exception.getMessage()));
	}

	@ExceptionHandler(IllegalArgumentException.class)
	ResponseEntity<Map<String, String>> invalidRequest(IllegalArgumentException exception) {
		return ResponseEntity.badRequest().body(Map.of("error", exception.getMessage()));
	}
}
