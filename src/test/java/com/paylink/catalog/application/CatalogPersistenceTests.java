package com.paylink.catalog.application;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.junit.jupiter.api.Assertions.assertThrows;

import com.paylink.PaylinkTestPorts;
import com.paylink.audit.application.AuditRecordFinder;
import com.paylink.audit.application.AuditRecordQuery;
import com.paylink.audit.application.AuditRecordWriter;
import org.springframework.test.context.bean.override.mockito.MockitoSpyBean;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.doThrow;
import com.paylink.catalog.api.BillerView;
import com.paylink.catalog.api.InputFieldView;
import com.paylink.catalog.domain.BillerRepository;
import com.paylink.catalog.domain.CatalogAuditRepository;
import com.paylink.catalog.domain.FieldType;
import java.math.BigDecimal;
import java.util.List;
import java.util.Map;
import java.util.UUID;

import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.context.annotation.Import;

@SpringBootTest(properties = {
		"spring.datasource.url=jdbc:h2:mem:catalog-persistence;MODE=PostgreSQL;DB_CLOSE_DELAY=-1",
		"spring.datasource.driver-class-name=org.h2.Driver",
		"spring.datasource.username=sa",
		"spring.datasource.password=",
		"spring.jpa.hibernate.ddl-auto=create-drop",
		"spring.flyway.enabled=false"
})
@Import(PaylinkTestPorts.class)
class CatalogPersistenceTests {

	@Autowired
	private CatalogManagementService managementService;

	@Autowired
	private CatalogApplicationService catalogService;

	@Autowired
	private PaymentCatalogAdapter paymentCatalog;

	@Autowired
	private BillerRepository billerRepository;

	@Autowired
	private CatalogAuditRepository auditRepository;

	@Autowired
	private AuditRecordFinder auditFinder;

	@MockitoSpyBean
	private AuditRecordWriter auditWriter;

	@Test
	void auditFailureRollsBackCatalogChanges() {
		String code = "ROLLBACK" + UUID.randomUUID().toString().replace("-", "").substring(0, 8);
		doThrow(new IllegalStateException("audit unavailable")).when(auditWriter).record(any());
		assertThrows(IllegalStateException.class, () -> managementService.createBiller("admin", code, "Test"));
		assertFalse(billerRepository.existsByCode(code.toUpperCase(java.util.Locale.ROOT)));
	}

	@Test
	void persistsAdminChangesAndExposesOnlyActiveServicesInStableFieldOrder() {
		String code = "TEST" + UUID.randomUUID().toString().replace("-", "").substring(0, 8);
		UUID billerId = managementService.createBiller("admin", code, "Test Utility");
		UUID serviceId = managementService.createService(
				"admin",
				billerId,
				"POWER",
				"Electricity",
				new BigDecimal("5.00"),
				new BigDecimal("1000.00"));
		managementService.addInputField(
				"admin",
				billerId,
				serviceId,
				"meter",
				"Meter number",
				FieldType.TEXT,
				true,
				"^[0-9]{6}$",
				6,
				6,
				null,
				null,
				1);

		BillerView view = catalogService.getAvailableBiller(billerId);

		assertEquals(code.toUpperCase(java.util.Locale.ROOT), view.code());
		assertEquals(List.of("meter"), view.services().get(0).inputFields().stream()
				.map(InputFieldView::fieldName)
				.toList());
		assertTrue(catalogService.validateInputs(serviceId, Map.of("meter", "123456")).valid());
		assertFalse(catalogService.validateInputs(serviceId, Map.of()).valid());
		assertTrue(auditRepository.count() >= 3);
		assertTrue(auditFinder.find(new AuditRecordQuery(null, null, null, null)).stream()
				.anyMatch(record -> record.action().equals("BILLER_CREATED")
						&& record.reason().contains(billerId.toString()) && record.reason().contains("admin")));
		var definition = paymentCatalog.findActiveService(view.code(), "POWER");
		assertEquals(serviceId, definition.serviceId());
		assertEquals(new BigDecimal("5.00"), definition.minimumAmount().amount());
		paymentCatalog.validateInputs(definition, Map.of("meter", "123456"));
		assertThrows(IllegalArgumentException.class, () -> paymentCatalog.validateInputs(definition, Map.of()));

		managementService.setServiceActive("admin", billerId, serviceId, false);
		assertEquals(List.of(), catalogService.getAvailableBiller(billerId).services());
		assertThrows(CatalogNotFoundException.class, () -> paymentCatalog.findActiveService(view.code(), "POWER"));

		managementService.setBillerActive("admin", billerId, false);
		assertFalse(catalogService.listAvailableBillers().stream()
				.anyMatch(biller -> biller.id().equals(billerId)));
		assertTrue(billerRepository.findById(billerId).isPresent());
	}
}
