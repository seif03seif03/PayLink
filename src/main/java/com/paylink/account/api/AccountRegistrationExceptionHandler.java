package com.paylink.account.api;

import java.util.Map;

import com.paylink.account.application.DuplicateAccountPhoneException;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.ExceptionHandler;
import org.springframework.web.bind.annotation.RestControllerAdvice;

@RestControllerAdvice(assignableTypes = AccountRegistrationController.class)
public class AccountRegistrationExceptionHandler {
	@ExceptionHandler(DuplicateAccountPhoneException.class)
	ResponseEntity<Map<String, String>> duplicatePhone(DuplicateAccountPhoneException exception) {
		return ResponseEntity.status(HttpStatus.CONFLICT).body(Map.of("error", exception.getMessage()));
	}
}
