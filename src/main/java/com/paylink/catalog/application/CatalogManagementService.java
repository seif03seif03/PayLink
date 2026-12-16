package com.paylink.catalog.application;

import com.paylink.catalog.domain.Biller;
import com.paylink.catalog.domain.BillerRepository;
import com.paylink.catalog.domain.BillerService;
import com.paylink.catalog.domain.BillerServiceRepository;
import com.paylink.catalog.domain.FieldType;
import com.paylink.catalog.domain.ServiceInputField;
import com.paylink.catalog.domain.ServiceInputFieldRepository;
import com.paylink.catalog.domain.ValidationRule;
import java.math.BigDecimal;
import java.util.Locale;
import java.util.UUID;

import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
public class CatalogManagementService {

	private final BillerRepository billerRepository;
	private final BillerServiceRepository serviceRepository;
	private final ServiceInputFieldRepository fieldRepository;
	private final CatalogAuditService auditService;

	public CatalogManagementService(
			BillerRepository billerRepository,
			BillerServiceRepository serviceRepository,
			ServiceInputFieldRepository fieldRepository,
			CatalogAuditService auditService) {
		this.billerRepository = billerRepository;
		this.serviceRepository = serviceRepository;
		this.fieldRepository = fieldRepository;
		this.auditService = auditService;
	}

	@Transactional
	public UUID createBiller(String actor, String code, String name) {
		String normalizedCode = code.trim().toUpperCase(Locale.ROOT);
		if (billerRepository.existsByCode(normalizedCode)) {
			throw new DuplicateCatalogCodeException("Biller code already exists");
		}
		Biller biller = billerRepository.save(new Biller(normalizedCode, name, true));
		auditService.record(actor, "BILLER_CREATED", "BILLER", biller.getId());
		return biller.getId();
	}

	@Transactional
	public void updateBiller(String actor, UUID billerId, String name) {
		Biller biller = findBiller(billerId);
		biller.updateDetails(name);
		auditService.record(actor, "BILLER_UPDATED", "BILLER", billerId);
	}

	@Transactional
	public void setBillerActive(String actor, UUID billerId, boolean active) {
		Biller biller = findBiller(billerId);
		if (active) {
			biller.activate();
		} else {
			biller.deactivate();
		}
		auditService.record(
				actor,
				active ? "BILLER_ACTIVATED" : "BILLER_DISABLED",
				"BILLER",
				billerId);
	}

	@Transactional
	public UUID createService(
			String actor,
			UUID billerId,
			String serviceCode,
			String name,
			BigDecimal minimumAmount,
			BigDecimal maximumAmount) {
		Biller biller = findBiller(billerId);
		String normalizedCode = serviceCode.trim().toUpperCase(Locale.ROOT);
		if (serviceRepository.existsByBillerIdAndServiceCode(billerId, normalizedCode)) {
			throw new DuplicateCatalogCodeException("Service code already exists for this biller");
		}
		BillerService service = new BillerService(
				normalizedCode,
				name,
				minimumAmount,
				maximumAmount,
				true);
		biller.addService(service);
		BillerService saved = serviceRepository.save(service);
		auditService.record(actor, "SERVICE_CREATED", "BILLER_SERVICE", saved.getId());
		return saved.getId();
	}

	@Transactional
	public void updateService(
			String actor,
			UUID billerId,
			UUID serviceId,
			String name,
			BigDecimal minimumAmount,
			BigDecimal maximumAmount) {
		BillerService service = findService(billerId, serviceId);
		service.updateDetails(name, minimumAmount, maximumAmount);
		auditService.record(actor, "SERVICE_UPDATED", "BILLER_SERVICE", serviceId);
	}

	@Transactional
	public void setServiceActive(String actor, UUID billerId, UUID serviceId, boolean active) {
		BillerService service = findService(billerId, serviceId);
		if (active) {
			service.activate();
		} else {
			service.deactivate();
		}
		auditService.record(
				actor,
				active ? "SERVICE_ACTIVATED" : "SERVICE_DISABLED",
				"BILLER_SERVICE",
				serviceId);
	}

	@Transactional
	public UUID addInputField(
			String actor,
			UUID billerId,
			UUID serviceId,
			String fieldName,
			String label,
			FieldType fieldType,
			boolean required,
			String regex,
			Integer minLength,
			Integer maxLength,
			BigDecimal minValue,
			BigDecimal maxValue,
			int displayOrder) {
		BillerService service = findService(billerId, serviceId);
		ValidationRule validationRule = new ValidationRule(
				regex,
				minLength,
				maxLength,
				minValue,
				maxValue);
		ServiceInputField field = new ServiceInputField(
				fieldName,
				label,
				fieldType,
				required,
				validationRule,
				displayOrder);
		service.addInputField(field);
		ServiceInputField saved = fieldRepository.save(field);
		auditService.record(actor, "INPUT_FIELD_CREATED", "SERVICE_INPUT_FIELD", saved.getId());
		return saved.getId();
	}

	private Biller findBiller(UUID billerId) {
		return billerRepository.findById(billerId)
				.orElseThrow(() -> new CatalogNotFoundException("Biller was not found"));
	}

	private BillerService findService(UUID billerId, UUID serviceId) {
		return serviceRepository.findByIdAndBillerId(serviceId, billerId)
				.orElseThrow(() -> new CatalogNotFoundException("Biller service was not found"));
	}
}
