package com.paylink.account.api;

import com.paylink.account.application.AccountVerificationService;
import jakarta.validation.Valid;
import org.springframework.http.HttpStatus;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/api/accounts/me/verification-requests")
public class CustomerVerificationController {
	private final AccountVerificationService verification;

	public CustomerVerificationController(AccountVerificationService verification) {
		this.verification = verification;
	}

	@PostMapping
	@ResponseStatus(HttpStatus.CREATED)
	public VerificationRequestResponse submit(@AuthenticationPrincipal Jwt jwt,
			@Valid @RequestBody VerificationSubmissionRequest request) {
		return VerificationRequestResponse.from(verification.requestVerification(
				AccountJwtIdentity.accountId(jwt), request.simulatedId()));
	}
}
