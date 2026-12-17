package com.paylink.fees.application;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.math.BigDecimal;
import java.time.Clock;
import java.time.Instant;
import java.time.ZoneOffset;
import java.util.UUID;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.test.context.TestConfiguration;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Import;
import org.springframework.context.annotation.Primary;

import com.paylink.PaylinkTestPorts;
import com.paylink.contracts.common.Money;
import com.paylink.contracts.fee.FeeQuote;
import com.paylink.contracts.fee.PaymentLimitRule;
import com.paylink.contracts.fee.PaymentLimitRulePort;
import com.paylink.contracts.account.VerificationLevel;
import com.paylink.fees.domain.FeeRule;
import com.paylink.fees.domain.FeeRuleType;
import com.paylink.fees.domain.LimitRule;
import com.paylink.fees.domain.Promotion;
import com.paylink.fees.infrastructure.FeeRuleRepository;
import com.paylink.fees.infrastructure.LimitRuleRepository;
import com.paylink.fees.infrastructure.PromotionRepository;

@SpringBootTest
@Import({FeePricingIntegrationTests.FixedClockConfiguration.class, PaylinkTestPorts.class})
class FeePricingIntegrationTests {
	private static final Instant NOW = Instant.parse("2026-12-12T12:00:00Z");
	private static final UUID BILLER_ID = UUID.randomUUID();

	@Autowired
	private FeeRuleRepository feeRuleRepository;

	@Autowired
	private PromotionRepository promotionRepository;

	@Autowired
	private LimitRuleRepository limitRuleRepository;

	@Autowired
	private FeeCalculationService feeCalculationService;

	@Autowired
	private PaymentLimitRulePort paymentLimitRulePort;

	@Autowired
	private FeeConfigurationService feeConfigurationService;

	@BeforeEach
	void clearConfiguration() {
		promotionRepository.deleteAllInBatch();
		feeRuleRepository.deleteAllInBatch();
		limitRuleRepository.deleteAllInBatch();
	}

	@Test
	void fixedFeeReturnsExactFeeAndTotal() {
		UUID serviceId = UUID.randomUUID();
		feeRuleRepository.saveAndFlush(fixedRule(serviceId, BILLER_ID,
				new BigDecimal("2.50"), NOW.minusSeconds(60), NOW.plusSeconds(3600)));

		FeeQuote quote = feeCalculationService.quote(serviceId, money("350.00"));

		assertMoney("2.50", quote.fee());
		assertMoney("352.50", quote.total());
		assertFalse(quote.promotionApplied());
	}

	@Test
	void percentageFeeAppliesMinimumAndRoundsCalculatedFeeOnce() {
		UUID minimumService = UUID.randomUUID();
		UUID percentageService = UUID.randomUUID();
		feeRuleRepository.saveAndFlush(percentageRule(minimumService, BILLER_ID));
		feeRuleRepository.saveAndFlush(percentageRule(percentageService, BILLER_ID));

		FeeQuote minimumQuote = feeCalculationService.quote(minimumService, money("50.00"));
		FeeQuote percentageQuote = feeCalculationService.quote(percentageService, money("200.00"));

		assertMoney("1.00", minimumQuote.fee());
		assertMoney("51.00", minimumQuote.total());
		assertMoney("3.00", percentageQuote.fee());
		assertMoney("203.00", percentageQuote.total());
	}

	@Test
	void tieredFeeUsesLowerFeeAtThresholdAndUpperFeeAbove() {
		UUID serviceId = UUID.randomUUID();
		FeeRule tieredRule = new FeeRule(serviceId, BILLER_ID, FeeRuleType.TIERED, null, null,
				null, new BigDecimal("200.00"), new BigDecimal("2.00"),
				new BigDecimal("4.00"), NOW.minusSeconds(60), NOW.plusSeconds(3600), true);
		feeRuleRepository.saveAndFlush(tieredRule);

		FeeQuote atThreshold = feeCalculationService.quote(serviceId, money("200.00"));
		FeeQuote aboveThreshold = feeCalculationService.quote(serviceId, money("201.00"));

		assertMoney("2.00", atThreshold.fee());
		assertMoney("202.00", atThreshold.total());
		assertMoney("4.00", aboveThreshold.fee());
		assertMoney("205.00", aboveThreshold.total());
	}

	@Test
	void activePromotionSetsFeeToZeroAndExpiredPromotionDoesNotApply() {
		UUID activeService = UUID.randomUUID();
		UUID expiredService = UUID.randomUUID();
		UUID expiredBiller = UUID.randomUUID();
		feeRuleRepository.saveAndFlush(fixedRule(activeService, BILLER_ID,
				new BigDecimal("2.50"), NOW.minusSeconds(60), NOW.plusSeconds(3600)));
		feeRuleRepository.saveAndFlush(fixedRule(expiredService, expiredBiller,
				new BigDecimal("2.50"), NOW.minusSeconds(60), NOW.plusSeconds(3600)));
		promotionRepository.saveAndFlush(new Promotion(BILLER_ID, NOW, NOW.plusSeconds(60), true));
		promotionRepository.saveAndFlush(
				new Promotion(expiredBiller, NOW.minusSeconds(60), NOW, true));

		FeeQuote activeQuote = feeCalculationService.quote(activeService, money("350.00"));
		FeeQuote expiredQuote = feeCalculationService.quote(expiredService, money("350.00"));

		assertMoney("0.00", activeQuote.fee());
		assertMoney("350.00", activeQuote.total());
		assertTrue(activeQuote.promotionApplied());
		assertMoney("2.50", expiredQuote.fee());
		assertFalse(expiredQuote.promotionApplied());
	}

	@Test
	void commissionIsFortyPercentAndZeroForZeroFee() {
		assertMoney("1.00", feeCalculationService.agentCommission(money("2.50")));
		assertMoney("0.00", feeCalculationService.agentCommission(money("0.00")));
	}

	@Test
	void replacingConfigurationChangesNewQuotesAndPreservesExistingQuoteValues() {
		UUID serviceId = UUID.randomUUID();
		FeeRule oldRule = feeRuleRepository.saveAndFlush(fixedRule(serviceId, BILLER_ID,
				new BigDecimal("2.50"), NOW.minusSeconds(60), NOW.plusSeconds(3600)));
		FeeQuote existingQuote = feeCalculationService.quote(serviceId, money("350.00"));

		FeeRule newRule = feeConfigurationService.replaceFeeRule(fixedRule(serviceId, BILLER_ID,
				new BigDecimal("4.00"), NOW, NOW.plusSeconds(3600)));
		FeeQuote newQuote = feeCalculationService.quote(serviceId, money("350.00"));

		assertMoney("2.50", existingQuote.fee());
		assertMoney("352.50", existingQuote.total());
		assertMoney("4.00", newQuote.fee());
		assertMoney("354.00", newQuote.total());
		assertNotEquals(oldRule.getId(), newRule.getId());
		assertEquals(NOW, feeRuleRepository.findById(oldRule.getId()).orElseThrow().getActiveUntil());
	}

	@Test
	void replacementVersionsAreAlsoSupportedForPromotionsAndLimits() {
		Promotion previousPromotion = promotionRepository.saveAndFlush(
				new Promotion(BILLER_ID, NOW.minusSeconds(60), NOW.plusSeconds(3600), true));
		Promotion nextPromotion = feeConfigurationService.replacePromotion(
				new Promotion(BILLER_ID, NOW, NOW.plusSeconds(3600), true));
		LimitRule previousLimit = limitRuleRepository.saveAndFlush(limitRule(
				NOW.minusSeconds(60), NOW.plusSeconds(3600)));
		LimitRule nextLimit = feeConfigurationService.replaceLimitRule(
				limitRule(NOW, NOW.plusSeconds(3600)));

		assertNotEquals(previousPromotion.getId(), nextPromotion.getId());
		assertEquals(NOW, promotionRepository.findById(previousPromotion.getId())
				.orElseThrow().getEndsAt());
		assertNotEquals(previousLimit.getId(), nextLimit.getId());
		assertEquals(NOW, limitRuleRepository.findById(previousLimit.getId())
				.orElseThrow().getActiveUntil());
	}

	@Test
	void exposesEffectivePaymentLimitsByVerificationLevel() {
		limitRuleRepository.saveAndFlush(limitRule(VerificationLevel.BASIC,
				new BigDecimal("5000.00"), NOW.minusSeconds(60), NOW.plusSeconds(3600)));
		limitRuleRepository.saveAndFlush(limitRule(VerificationLevel.VERIFIED,
				new BigDecimal("30000.00"), NOW.minusSeconds(60), NOW.plusSeconds(3600)));

		PaymentLimitRule basic = paymentLimitRulePort.findRequired(VerificationLevel.BASIC, NOW);
		PaymentLimitRule verified = paymentLimitRulePort.findRequired(VerificationLevel.VERIFIED, NOW);

		assertEquals(money("5000.00"), basic.dailyLimit());
		assertEquals(money("30000.00"), verified.dailyLimit());
		assertEquals(money("5.00"), basic.minimumPayment());
		assertEquals(money("10000.00"), verified.maximumPayment());
	}

	private FeeRule fixedRule(UUID serviceId, UUID billerId, BigDecimal amount,
			Instant activeFrom, Instant activeUntil) {
		return new FeeRule(serviceId, billerId, FeeRuleType.FIXED, amount, null, null,
				null, null, null, activeFrom, activeUntil, true);
	}

	private FeeRule percentageRule(UUID serviceId, UUID billerId) {
		return new FeeRule(serviceId, billerId, FeeRuleType.PERCENTAGE, null,
				new BigDecimal("0.0150"), new BigDecimal("1.00"), null, null, null,
				NOW.minusSeconds(60), NOW.plusSeconds(3600), true);
	}

	private LimitRule limitRule(Instant activeFrom, Instant activeUntil) {
		return new LimitRule(VerificationLevel.BASIC, new BigDecimal("5000.00"),
				new BigDecimal("5.00"), new BigDecimal("10000.00"), activeFrom, activeUntil, true);
	}

	private LimitRule limitRule(VerificationLevel level, BigDecimal dailyLimit,
			Instant activeFrom, Instant activeUntil) {
		return new LimitRule(level, dailyLimit, new BigDecimal("5.00"),
				new BigDecimal("10000.00"), activeFrom, activeUntil, true);
	}

	private Money money(String amount) {
		return Money.of(new BigDecimal(amount));
	}

	private void assertMoney(String expected, Money actual) {
		assertEquals(new BigDecimal(expected), actual.amount());
	}

	@TestConfiguration(proxyBeanMethods = false)
	static class FixedClockConfiguration {
		@Bean
		@Primary
		Clock fixedFeeClock() {
			return Clock.fixed(NOW, ZoneOffset.UTC);
		}
	}
}
