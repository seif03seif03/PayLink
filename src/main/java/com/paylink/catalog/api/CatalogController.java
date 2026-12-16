package com.paylink.catalog.api;

import java.util.List;
import java.util.Map;
import java.util.UUID;

import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/api/catalog")
public class CatalogController {

	private final BillerCatalogPort catalogService;

	public CatalogController(BillerCatalogPort catalogService) {
		this.catalogService = catalogService;
	}

	@GetMapping("/billers")
	public List<BillerView> listBillers() {
		return catalogService.listAvailableBillers();
	}

	@GetMapping("/billers/{billerId}")
	public BillerView getBiller(@PathVariable UUID billerId) {
		return catalogService.getAvailableBiller(billerId);
	}

	@PostMapping("/services/{serviceId}/validate")
	public CatalogInputValidationResult validateInputs(
			@PathVariable UUID serviceId,
			@RequestBody Map<String, String> values) {
		return catalogService.validateInputs(serviceId, values);
	}
}
