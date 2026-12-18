package com.paylink.config;

import java.util.List;

import io.swagger.v3.oas.models.Components;
import io.swagger.v3.oas.models.OpenAPI;
import io.swagger.v3.oas.models.info.Info;
import io.swagger.v3.oas.models.Operation;
import io.swagger.v3.oas.models.PathItem;
import io.swagger.v3.oas.models.responses.ApiResponse;
import io.swagger.v3.oas.models.security.SecurityRequirement;
import io.swagger.v3.oas.models.security.SecurityScheme;
import org.springdoc.core.customizers.OpenApiCustomizer;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

/** Documents existing API authentication and route access. */
@Configuration(proxyBeanMethods = false)
public class OpenApiConfiguration {
	private static final String BEARER = "bearerAuth";
	private static final String CALLBACK = "topUpNetSignature";

	@Bean
	OpenAPI paylinkOpenApi() {
		return new OpenAPI().info(new Info().title("PayLink API").version("1.0.0")
				.description("Bill payments, wallets, account management, catalog and administration. "
						+ "Money amounts are EGP decimals. Payment creation uses an inquiry quote and an "
						+ "Idempotency-Key; an UNKNOWN payment retains its hold until definitive evidence."))
				.components(new Components()
						.addSecuritySchemes(BEARER, new SecurityScheme().type(SecurityScheme.Type.HTTP)
								.scheme("bearer").bearerFormat("JWT")
								.description("JWT subject is an account UUID; roles are supplied in the roles claim."))
						.addSecuritySchemes(CALLBACK, new SecurityScheme().type(SecurityScheme.Type.APIKEY)
								.in(SecurityScheme.In.HEADER).name("X-TopUpNet-Signature")
								.description("HMAC-SHA256 signature over the canonical callback fields; "
										+ "the timestamp must be within the replay window.")));
	}

	@Bean
	OpenApiCustomizer documentSecurityBoundaries() {
		return openApi -> openApi.getPaths().forEach((path, item) -> {
			String scheme = securityScheme(path);
			if (scheme != null) {
				item.readOperations().forEach(operation -> {
					operation.setSecurity(List.of(new SecurityRequirement().addList(scheme)));
					String access = accessDescription(path);
					operation.setDescription(operation.getDescription() == null ? access
							: operation.getDescription() + "\n\n" + access);
				});
			}
			item.readOperationsMap().forEach((method, operation) -> {
				String description = businessDescription(path, method);
				if (description != null) {
					operation.setDescription(operation.getDescription() == null ? description
							: description + "\n\n" + operation.getDescription());
				}
			});
			if (path.equals("/api/accounts") && item.getPost() != null) {
				moveSuccessResponse(item.getPost(), "201", "Customer account created");
			}
			if (path.startsWith("/api/admin/catalog/billers")) {
				if (item.getPost() != null) {
					moveSuccessResponse(item.getPost(), "201", "Resource created");
				}
				if (item.getPut() != null) {
					moveSuccessResponse(item.getPut(), "204", "Resource updated");
				}
				if (item.getPatch() != null) {
					moveSuccessResponse(item.getPatch(), "204", "Resource updated");
				}
			}
			if (path.equals("/api/callbacks/topupnet") && item.getPost() != null) {
				var responses = item.getPost().getResponses();
				ApiResponse success = responses.get("200");
				if (success != null) {
					success.setDescription("Callback was already received");
					responses.addApiResponse("202", new ApiResponse().description("New callback accepted")
							.content(success.getContent()));
				}
				responses.addApiResponse("404", new ApiResponse().description("Payment reference not found"));
			}
		});
	}

	private void moveSuccessResponse(Operation operation, String code, String description) {
		ApiResponse old = operation.getResponses().remove("200");
		ApiResponse result = old == null ? new ApiResponse() : old;
		result.setDescription(description);
		if ("204".equals(code)) {
			result.setContent(null);
		}
		operation.getResponses().addApiResponse(code, result);
	}

	private String businessDescription(String path, PathItem.HttpMethod method) {
		if (path.equals("/api/accounts") && method == PathItem.HttpMethod.POST) {
			return "Register a customer with a BASIC verification level and an empty wallet.";
		}
		if (path.equals("/api/payments/inquiries")) {
			return "Inquire with the biller and obtain a short-lived quote with server-calculated fees. "
					+ "An agent supplies customerAccountId; a customer can only use their own account.";
		}
		if (path.equals("/api/payments") && method == PathItem.HttpMethod.POST) {
			return "Submit the unexpired quote with the same biller, service and inputs. "
					+ "Use Idempotency-Key to safely replay an identical request. "
					+ "An UNKNOWN outcome keeps funds held until definitive provider evidence.";
		}
		if (path.equals("/api/payments/wallet/card-topups")) {
			return "Simulated card top-up. Use paymentToken SIMULATED_APPROVED to simulate authorization; "
					+ "the Idempotency-Key identifies the operation. Do not send card details.";
		}
		if (path.equals("/api/payments/wallet/agent-cash")) {
			return "Atomically debit the agent wallet and credit the customer wallet. "
					+ "The Idempotency-Key identifies the transfer.";
		}
		if (path.equals("/api/payments/search")) {
			return "Search by payment reference and return payment details and notification status.";
		}
		if (path.equals("/api/callbacks/topupnet")) {
			return "Accept a signed definitive provider callback. Repeated event IDs are deduplicated.";
		}
		if (path.equals("/api/admin/reconciliation/{billerCode}/{businessDate}")) {
			return "Upload settlement CSV as text/csv or text/plain, using the X-Settlement-File-Name header. "
					+ "CSV header: payment_reference,biller_reference,amount,status.";
		}
		return null;
	}

	private String accessDescription(String path) {
		if (path.startsWith("/api/admin/")) { return "Requires the ADMIN role."; }
		if (path.startsWith("/api/support/")) { return "Requires the SUPPORT role."; }
		if (path.startsWith("/api/accounts/me/")) { return "Requires CUSTOMER or AGENT role."; }
		if (path.equals("/api/payments/search")) { return "Requires SUPPORT or ADMIN role; lookup is audited."; }
		if (path.equals("/api/payments/wallet/agent-cash")) { return "Requires the AGENT role."; }
		if (path.startsWith("/api/payments")) {
			return "Requires an authenticated JWT. Payment access also depends on the role and account ownership.";
		}
		return "Requires a valid TopUpNet HMAC signature and a recent callback timestamp.";
	}

	private String securityScheme(String path) {
		if (path.equals("/api/callbacks/topupnet")) {
			return CALLBACK;
		}
		if (path.equals("/api/payments") || path.startsWith("/api/payments/")
				|| path.equals("/api/admin") || path.startsWith("/api/admin/")
				|| path.startsWith("/api/support/") || path.startsWith("/api/accounts/me/")) {
			return BEARER;
		}
		return null;
	}
}
