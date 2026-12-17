package com.paylink.fees.api;

import java.math.BigDecimal;
import java.time.Instant;
import java.util.UUID;

import jakarta.validation.Valid;
import jakarta.validation.constraints.AssertTrue;
import jakarta.validation.constraints.DecimalMax;
import jakarta.validation.constraints.DecimalMin;
import jakarta.validation.constraints.Digits;
import jakarta.validation.constraints.NotNull;

import org.springframework.http.HttpStatus;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.server.ResponseStatusException;

import com.paylink.contracts.account.VerificationLevel;
import com.paylink.fees.domain.FeeRuleType;
import com.paylink.fees.domain.FeeRule;
import com.paylink.fees.domain.LimitRule;
import com.paylink.fees.domain.Promotion;
import com.paylink.fees.application.AuditedFeeAdministrationService;

/** Admin-only effective-dated configuration changes. */
@RestController
@RequestMapping("/api/admin")
public class FeeAdministrationController {
	private final AuditedFeeAdministrationService administration;

	public FeeAdministrationController(AuditedFeeAdministrationService administration) {
		this.administration = administration;
	}
	public record FeeRequest(@NotNull UUID serviceId, @NotNull UUID billerId, @NotNull FeeRuleType ruleType,
			@DecimalMin("0") @Digits(integer = 10, fraction = 2) BigDecimal fixedAmount,
			@DecimalMin("0") @DecimalMax("1") @Digits(integer = 3, fraction = 4) BigDecimal percentageRate,
			@DecimalMin("0") @Digits(integer = 10, fraction = 2) BigDecimal minimumFee,
			@DecimalMin("0") @Digits(integer = 10, fraction = 2) BigDecimal thresholdAmount,
			@DecimalMin("0") @Digits(integer = 10, fraction = 2) BigDecimal lowerTierFee,
			@DecimalMin("0") @Digits(integer = 10, fraction = 2) BigDecimal upperTierFee,
			@NotNull Instant activeFrom, @NotNull Instant activeUntil) {
		@AssertTrue
		public boolean isValidValues() {
			if (ruleType == null) {
				return false;
			}
			return switch (ruleType) {
				case FIXED -> fixedAmount != null && percentageRate == null && minimumFee == null
						&& thresholdAmount == null && lowerTierFee == null && upperTierFee == null;
				case PERCENTAGE -> fixedAmount == null && percentageRate != null && minimumFee != null
						&& thresholdAmount == null && lowerTierFee == null && upperTierFee == null;
				case TIERED -> fixedAmount == null && percentageRate == null && minimumFee == null
						&& thresholdAmount != null && lowerTierFee != null && upperTierFee != null;
			};
		}
		@AssertTrue
		public boolean isValidWindow() {
			return activeFrom != null && activeUntil != null && activeFrom.isBefore(activeUntil);
		}
	}

	public record LimitRequest(@NotNull VerificationLevel verificationLevel,
			@NotNull @DecimalMin(value = "0", inclusive = false) @Digits(integer = 10, fraction = 2)
			BigDecimal dailyLimit,
			@NotNull @DecimalMin("0") @Digits(integer = 10, fraction = 2) BigDecimal minimumPayment,
			@NotNull @DecimalMin("0") @Digits(integer = 10, fraction = 2) BigDecimal maximumPayment,
			@NotNull Instant activeFrom, @NotNull Instant activeUntil) {
		@AssertTrue
		public boolean isValidValues() {
			return minimumPayment != null && maximumPayment != null
					&& maximumPayment.compareTo(minimumPayment) >= 0;
		}
		@AssertTrue
		public boolean isValidWindow() {
			return activeFrom != null && activeUntil != null && activeFrom.isBefore(activeUntil);
		}
	}

	public record PromotionRequest(@NotNull UUID billerId, @NotNull Instant startsAt, @NotNull Instant endsAt) {
		@AssertTrue
		public boolean isValidWindow() {
			return startsAt != null && endsAt != null && startsAt.isBefore(endsAt);
		}
	}

	@PostMapping("/fees")
	public void fees(@AuthenticationPrincipal Jwt jwt, @Valid @RequestBody FeeRequest request) {
		administration.replaceFee(actorId(jwt), new FeeRule(request.serviceId(), request.billerId(),
				request.ruleType(), request.fixedAmount(), request.percentageRate(), request.minimumFee(),
				request.thresholdAmount(), request.lowerTierFee(), request.upperTierFee(),
				request.activeFrom(), request.activeUntil(), true));
	}

	@PostMapping("/limits")
	public void limits(@AuthenticationPrincipal Jwt jwt, @Valid @RequestBody LimitRequest request) {
		administration.replaceLimit(actorId(jwt), new LimitRule(request.verificationLevel(), request.dailyLimit(),
				request.minimumPayment(), request.maximumPayment(), request.activeFrom(), request.activeUntil(), true));
	}

	@PostMapping("/promotions")
	public void promotions(@AuthenticationPrincipal Jwt jwt, @Valid @RequestBody PromotionRequest request) {
		administration.replacePromotion(actorId(jwt), new Promotion(request.billerId(), request.startsAt(),
				request.endsAt(), true));
	}

	private UUID actorId(Jwt jwt) {
		try {
			return UUID.fromString(jwt.getSubject());
		} catch (IllegalArgumentException | NullPointerException invalid) {
			throw new ResponseStatusException(HttpStatus.FORBIDDEN, "A valid administrator identity is required");
		}
	}
}
