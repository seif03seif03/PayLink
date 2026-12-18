package com.paylink.account.api;

import java.net.URI;

import com.paylink.account.application.AccountRegistrationService;
import com.paylink.account.application.RegisterCustomerCommand;
import jakarta.validation.Valid;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/api/accounts")
public class AccountRegistrationController {
	private final AccountRegistrationService registration;

	public AccountRegistrationController(AccountRegistrationService registration) {
		this.registration = registration;
	}

	@PostMapping
	public ResponseEntity<AccountRegistrationResponse> register(
			@Valid @RequestBody AccountRegistrationRequest request) {
		var accountId = registration.registerCustomer(new RegisterCustomerCommand(
				request.phone(), request.displayName(), request.password()));
		return ResponseEntity.created(URI.create("/api/accounts/" + accountId))
				.body(new AccountRegistrationResponse(accountId));
	}
}
