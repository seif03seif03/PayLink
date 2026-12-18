package com.paylink.audit.infrastructure;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.doThrow;

import java.math.BigDecimal;
import java.time.Instant;
import java.util.UUID;

import com.paylink.audit.application.AuditRecordFinder;
import com.paylink.audit.application.AuditRecordQuery;
import com.paylink.audit.application.AuditRecordWriter;
import com.paylink.fees.application.AuditedFeeAdministrationService;
import com.paylink.fees.application.FeeConfigurationService;
import com.paylink.fees.application.FeeTimeConfiguration;
import com.paylink.fees.domain.FeeRule;
import com.paylink.fees.domain.FeeRuleType;
import com.paylink.fees.domain.LimitRule;
import com.paylink.fees.domain.Promotion;
import com.paylink.contracts.account.VerificationLevel;
import com.paylink.fees.infrastructure.FeeRuleRepository;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.data.jpa.test.autoconfigure.DataJpaTest;
import org.springframework.context.annotation.Import;
import org.springframework.test.context.bean.override.mockito.MockitoSpyBean;
import org.springframework.transaction.annotation.Propagation;
import org.springframework.transaction.annotation.Transactional;

@DataJpaTest(properties = {"spring.flyway.enabled=false", "spring.jpa.hibernate.ddl-auto=create-drop"})
@Import({AuditedFeeAdministrationService.class, FeeConfigurationService.class, FeeTimeConfiguration.class,
		AuditRecordWriter.class, AuditRecordFinder.class, JpaAuditRecordStore.class})
@Transactional(propagation = Propagation.NOT_SUPPORTED)
class AuditedFeeAdministrationIntegrationTests {
	@Autowired private AuditedFeeAdministrationService administration;
	@Autowired private FeeRuleRepository rules;
	@Autowired private AuditRecordFinder auditFinder;
	@MockitoSpyBean private AuditRecordWriter audit;

	@Test
	void successfulChangePersistsItsAuditRecordWithTheAdminIdentity() {
		UUID actor = UUID.randomUUID();
		UUID service = UUID.randomUUID();
		UUID biller = UUID.randomUUID();
		Instant start = Instant.now().plusSeconds(3600);
		administration.replaceFee(actor, fixedRule(service, biller, start, start.plusSeconds(3600)));
		var records = auditFinder.find(new AuditRecordQuery(null, null, actor, null));
		assertEquals(1, records.size());
		assertEquals("FEE_RULE_CHANGED", records.getFirst().action());
		assertEquals(actor, records.getFirst().actorAccountId());
		assertEquals(1, rules.findAll().stream().filter(rule -> service.equals(rule.getServiceId())).count());
	}

	@Test
	void limitAndPromotionChangesAreRecorded() {
		UUID actor = UUID.randomUUID();
		Instant from = Instant.now().plusSeconds(3600);
		Instant until = from.plusSeconds(3600);
		administration.replaceLimit(actor, new LimitRule(VerificationLevel.BASIC, new BigDecimal("5000.00"),
				new BigDecimal("5.00"), new BigDecimal("1000.00"), from, until, true));
		administration.replacePromotion(actor, new Promotion(UUID.randomUUID(), from, until, true));
		var actions = auditFinder.find(new AuditRecordQuery(null, null, actor, null)).stream()
				.map(record -> record.action()).collect(java.util.stream.Collectors.toSet());
		assertEquals(java.util.Set.of("PAYMENT_LIMIT_CHANGED", "PROMOTION_CHANGED"), actions);
	}

	@Test
	void auditFailureRollsBackTheReplacementAndPriorVersionClosure() {
		UUID service = UUID.randomUUID();
		UUID biller = UUID.randomUUID();
		Instant originalEnd = Instant.now().plusSeconds(7200).truncatedTo(java.time.temporal.ChronoUnit.MICROS);
		FeeRule original = rules.saveAndFlush(fixedRule(service, biller, Instant.now().minusSeconds(60), originalEnd));
		Instant replacementStart = Instant.now().plusSeconds(3600);
		doThrow(new IllegalStateException("audit unavailable")).when(audit).record(any());
		assertThrows(IllegalStateException.class, () -> administration.replaceFee(UUID.randomUUID(),
				fixedRule(service, biller, replacementStart, replacementStart.plusSeconds(3600))));
		assertEquals(1, rules.findAll().stream().filter(rule -> service.equals(rule.getServiceId())).count());
		assertEquals(originalEnd.truncatedTo(java.time.temporal.ChronoUnit.MICROS),
				rules.findById(original.getId()).orElseThrow().getActiveUntil());
	}

	private FeeRule fixedRule(UUID service, UUID biller, Instant from, Instant until) {
		return new FeeRule(service, biller, FeeRuleType.FIXED, new BigDecimal("2.50"), null, null,
				null, null, null, from, until, true);
	}
}
