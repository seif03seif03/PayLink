package com.paylink.account.api;

import com.paylink.account.application.AccountVerificationService;
import com.paylink.account.domain.UserAccount;
import jakarta.validation.Valid;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.web.bind.annotation.PatchMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/api/accounts/me/profile")
public class AccountProfileController {
	private final AccountVerificationService accounts;

	public AccountProfileController(AccountVerificationService accounts) {
		this.accounts = accounts;
	}

	@PatchMapping
	public AccountProfileResponse updateDisplayName(@AuthenticationPrincipal Jwt jwt,
			@Valid @RequestBody AccountProfileRequest request) {
		UserAccount updated = accounts.updateDisplayName(AccountJwtIdentity.accountId(jwt), request.displayName());
		return new AccountProfileResponse(updated.id(), updated.displayName());
	}
}
