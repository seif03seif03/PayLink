package com.paylink.account.api;

import java.util.UUID;

import com.paylink.account.application.AccountStatusService;
import com.paylink.contracts.account.AccountSnapshot;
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
@RequestMapping("/api/support/accounts")
public class SupportAccountController {
	private final AccountStatusService accounts;

	public SupportAccountController(AccountStatusService accounts) {
		this.accounts = accounts;
	}

	@GetMapping("/{accountId}")
	public AccountSnapshot find(@PathVariable UUID accountId) {
		return accounts.findRequired(accountId);
	}

	@PostMapping("/{accountId}/block")
	public void block(@AuthenticationPrincipal Jwt jwt, @PathVariable UUID accountId,
			@Valid @RequestBody AccountBlockRequest request) {
		accounts.blockBySupport(accountId, request.blockedUntil(), request.reason(),
				request.operationId(), AccountJwtIdentity.accountId(jwt));
	}

	@PostMapping("/{accountId}/unblock")
	public void unblock(@AuthenticationPrincipal Jwt jwt, @PathVariable UUID accountId,
			@Valid @RequestBody AccountUnblockRequest request) {
		accounts.unblockBySupport(accountId, request.reason(), request.operationId(),
				AccountJwtIdentity.accountId(jwt));
	}
}
