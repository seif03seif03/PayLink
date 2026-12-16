package com.paylink.catalog.application;

import com.paylink.contracts.catalog.BillerCatalogPort;
import com.paylink.catalog.api.BillerServiceView;
import com.paylink.catalog.api.BillerView;
import com.paylink.catalog.api.CatalogInputValidationResult;
import com.paylink.catalog.api.InputFieldView;
import com.paylink.catalog.domain.Biller;
import com.paylink.catalog.domain.BillerRepository;
import com.paylink.catalog.domain.BillerService;
import com.paylink.catalog.domain.BillerServiceRepository;
import com.paylink.catalog.domain.CatalogInputValidator;
import com.paylink.catalog.domain.ServiceInputField;
import java.util.Comparator;
import java.util.List;
import java.util.Map;
import java.util.UUID;

import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
public class CatalogApplicationService implements BillerCatalogPort, com.paylink.catalog.api.BillerCatalogPort {

	private final BillerRepository billerRepository;
	private final BillerServiceRepository serviceRepository;
	private final CatalogInputValidator inputValidator;

	public CatalogApplicationService(
			BillerRepository billerRepository,
			BillerServiceRepository serviceRepository) {
		this.billerRepository = billerRepository;
		this.serviceRepository = serviceRepository;
		this.inputValidator = new CatalogInputValidator();
	}

	@Transactional(readOnly = true)
	@Override
	public List<BillerView> listAvailableBillers() {
		return billerRepository.findAllByActiveTrueOrderByNameAsc().stream()
				.map(this::toAvailableBillerView)
				.toList();
	}

	@Transactional(readOnly = true)
	@Override
	public BillerView getAvailableBiller(UUID billerId) {
		Biller biller = billerRepository.findById(billerId)
				.filter(Biller::isActive)
				.orElseThrow(() -> new CatalogNotFoundException("Active biller was not found"));
		return toAvailableBillerView(biller);
	}

	@Transactional(readOnly = true)
	@Override
	public CatalogInputValidationResult validateInputs(UUID serviceId, Map<String, String> values) {
		BillerService service = serviceRepository.findById(serviceId)
				.filter(BillerService::isActive)
				.filter(candidate -> candidate.getBiller().isActive())
				.orElseThrow(() -> new CatalogNotFoundException("Active biller service was not found"));
		Map<String, String> errors = inputValidator.validate(service, values);
		return new CatalogInputValidationResult(errors.isEmpty(), errors);
	}

	private BillerView toAvailableBillerView(Biller biller) {
		List<BillerServiceView> services = biller.getServices().stream()
				.filter(BillerService::isActive)
				.sorted(Comparator.comparing(BillerService::getName))
				.map(this::toServiceView)
				.toList();
		return new BillerView(biller.getId(), biller.getCode(), biller.getName(), services);
	}

	private BillerServiceView toServiceView(BillerService service) {
		List<InputFieldView> fields = service.getInputFields().stream()
				.sorted(Comparator.comparingInt(ServiceInputField::getDisplayOrder))
				.map(field -> new InputFieldView(
						field.getId(),
						field.getFieldName(),
						field.getLabel(),
						field.getFieldType(),
						field.isRequired(),
						field.getDisplayOrder(),
						field.getValidationRule() == null
								? null : field.getValidationRule().getMinLength(),
						field.getValidationRule() == null
								? null : field.getValidationRule().getMaxLength(),
						field.getValidationRule() == null
								? null : field.getValidationRule().getMinValue(),
						field.getValidationRule() == null
								? null : field.getValidationRule().getMaxValue(),
						field.getValidationRule() == null
								? null : field.getValidationRule().getRegex()))
				.toList();
		return new BillerServiceView(
				service.getId(),
				service.getServiceCode(),
				service.getName(),
				service.getMinimumAmount(),
				service.getMaximumAmount(),
				fields);
	}
}
