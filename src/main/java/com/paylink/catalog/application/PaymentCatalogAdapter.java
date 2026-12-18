package com.paylink.catalog.application;

import java.util.Map;

import com.paylink.catalog.domain.BillerService;
import com.paylink.catalog.domain.BillerServiceRepository;
import com.paylink.catalog.domain.CatalogInputValidator;
import com.paylink.contracts.catalog.BillerCatalogPort;
import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Transactional;

/** Catalog read and validation boundary used by payment processing. */
@Component
public class PaymentCatalogAdapter implements BillerCatalogPort {
	private final BillerServiceRepository serviceRepository;
	private final CatalogInputValidator inputValidator = new CatalogInputValidator();

	public PaymentCatalogAdapter(BillerServiceRepository serviceRepository) {
		this.serviceRepository = serviceRepository;
	}

	@Transactional(readOnly = true, noRollbackFor = com.paylink.contracts.catalog.ServiceUnavailableException.class)
	@Override
	public com.paylink.contracts.catalog.BillerServiceDefinition findActiveService(String billerCode,
			String serviceCode) {
		BillerService service = serviceRepository.findByBillerCodeAndServiceCode(billerCode, serviceCode)
				.filter(BillerService::isActive).filter(candidate -> candidate.getBiller().isActive())
				.orElseThrow(() -> new CatalogNotFoundException("Active biller service was not found"));
		return new com.paylink.contracts.catalog.BillerServiceDefinition(service.getId(),
				service.getBiller().getCode(), service.getServiceCode(), true,
				com.paylink.contracts.common.Money.of(service.getMinimumAmount()),
				com.paylink.contracts.common.Money.of(service.getMaximumAmount()),
				service.getInputFields().stream().map(field ->
						new com.paylink.contracts.catalog.InputFieldDefinition(field.getFieldName(),
								field.isRequired(), field.getFieldType().name(),
								field.getValidationRule() == null ? null : field.getValidationRule().getRegex()))
						.toList());
	}

	@Transactional(readOnly = true)
	@Override
	public void validateInputs(com.paylink.contracts.catalog.BillerServiceDefinition service,
			Map<String, String> customerInputs) {
		BillerService entity = serviceRepository.findById(service.serviceId())
				.filter(BillerService::isActive).filter(candidate -> candidate.getBiller().isActive())
				.orElseThrow(() -> new CatalogNotFoundException("Active biller service was not found"));
		Map<String, String> errors = inputValidator.validate(entity, customerInputs);
		if (!errors.isEmpty()) {
			throw new IllegalArgumentException("Invalid customer inputs: " + errors);
		}
	}

}
