package com.paylink.account.api;

import java.util.List;

import com.paylink.account.application.AccountVerificationService;
import jakarta.validation.Valid;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/api/admin/accounts/verification-requests")
public class AdminVerificationController {
	private final AccountVerificationService verification;

	public AdminVerificationController(AccountVerificationService verification) {
		this.verification = verification;
	}

	@GetMapping
	public List<VerificationRequestResponse> pending() {
		return verification.pendingRequests().stream().map(VerificationRequestResponse::from).toList();
	}

	@PostMapping("/{requestId}/decision")
	public void decide(@AuthenticationPrincipal Jwt jwt, @PathVariable java.util.UUID requestId,
			@Valid @RequestBody VerificationDecisionRequest request) {
		verification.decideVerification(requestId, AccountJwtIdentity.accountId(jwt),
				request.approved(), request.reason());
	}
}
