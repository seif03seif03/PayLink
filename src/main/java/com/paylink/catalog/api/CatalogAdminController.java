package com.paylink.catalog.api;

import com.paylink.catalog.application.CatalogManagementService;
import java.net.URI;
import java.util.UUID;

import jakarta.validation.Valid;

import org.springframework.http.ResponseEntity;
import org.springframework.security.core.Authentication;
import org.springframework.web.bind.annotation.PatchMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/api/admin/catalog/billers")
public class CatalogAdminController {

	private final CatalogManagementService catalogManagementService;

	public CatalogAdminController(CatalogManagementService catalogManagementService) {
		this.catalogManagementService = catalogManagementService;
	}

	@PostMapping
	public ResponseEntity<ResourceIdResponse> createBiller(
			@Valid @RequestBody CreateBillerRequest request,
			Authentication authentication) {
		UUID id = catalogManagementService.createBiller(
				authentication.getName(),
				request.code(),
				request.name());
		return ResponseEntity.created(URI.create("/api/admin/catalog/billers/" + id))
				.body(new ResourceIdResponse(id));
	}

	@PutMapping("/{billerId}")
	public ResponseEntity<Void> updateBiller(
			@PathVariable UUID billerId,
			@Valid @RequestBody UpdateBillerRequest request,
			Authentication authentication) {
		catalogManagementService.updateBiller(authentication.getName(), billerId, request.name());
		return ResponseEntity.noContent().build();
	}

	@PatchMapping("/{billerId}/active")
	public ResponseEntity<Void> setBillerActive(
			@PathVariable UUID billerId,
			@RequestBody SetActiveRequest request,
			Authentication authentication) {
		catalogManagementService.setBillerActive(
				authentication.getName(),
				billerId,
				request.active());
		return ResponseEntity.noContent().build();
	}

	@PostMapping("/{billerId}/services")
	public ResponseEntity<ResourceIdResponse> createService(
			@PathVariable UUID billerId,
			@Valid @RequestBody CreateServiceRequest request,
			Authentication authentication) {
		UUID id = catalogManagementService.createService(
				authentication.getName(),
				billerId,
				request.serviceCode(),
				request.name(),
				request.minimumAmount(),
				request.maximumAmount());
		return ResponseEntity.created(
				URI.create("/api/admin/catalog/billers/" + billerId + "/services/" + id))
				.body(new ResourceIdResponse(id));
	}

	@PutMapping("/{billerId}/services/{serviceId}")
	public ResponseEntity<Void> updateService(
			@PathVariable UUID billerId,
			@PathVariable UUID serviceId,
			@Valid @RequestBody UpdateServiceRequest request,
			Authentication authentication) {
		catalogManagementService.updateService(
				authentication.getName(),
				billerId,
				serviceId,
				request.name(),
				request.minimumAmount(),
				request.maximumAmount());
		return ResponseEntity.noContent().build();
	}

	@PatchMapping("/{billerId}/services/{serviceId}/active")
	public ResponseEntity<Void> setServiceActive(
			@PathVariable UUID billerId,
			@PathVariable UUID serviceId,
			@RequestBody SetActiveRequest request,
			Authentication authentication) {
		catalogManagementService.setServiceActive(
				authentication.getName(),
				billerId,
				serviceId,
				request.active());
		return ResponseEntity.noContent().build();
	}

	@PostMapping("/{billerId}/services/{serviceId}/input-fields")
	public ResponseEntity<ResourceIdResponse> addInputField(
			@PathVariable UUID billerId,
			@PathVariable UUID serviceId,
			@Valid @RequestBody CreateInputFieldRequest request,
			Authentication authentication) {
		UUID id = catalogManagementService.addInputField(
				authentication.getName(),
				billerId,
				serviceId,
				request.fieldName(),
				request.label(),
				request.fieldType(),
				request.required(),
				request.regex(),
				request.minLength(),
				request.maxLength(),
				request.minValue(),
				request.maxValue(),
				request.displayOrder());
		return ResponseEntity.created(URI.create(
				"/api/admin/catalog/billers/" + billerId + "/services/" + serviceId
						+ "/input-fields/" + id))
				.body(new ResourceIdResponse(id));
	}
}
