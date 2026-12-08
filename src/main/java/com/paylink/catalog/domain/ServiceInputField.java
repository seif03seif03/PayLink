package com.paylink.catalog.domain;

import java.util.UUID;

import jakarta.persistence.Column;
import jakarta.persistence.Embedded;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.FetchType;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.JoinColumn;
import jakarta.persistence.ManyToOne;
import jakarta.persistence.Table;

@Entity
@Table(name = "service_input_field")
public class ServiceInputField {

	@Id
	@GeneratedValue(strategy = GenerationType.UUID)
	private UUID id;

	@ManyToOne(fetch = FetchType.LAZY, optional = false)
	@JoinColumn(name = "service_id", nullable = false)
	private BillerService billerService;

	@Column(name = "field_name", nullable = false, length = 100)
	private String fieldName;

	@Column(nullable = false, length = 255)
	private String label;

	@Enumerated(EnumType.STRING)
	@Column(name = "data_type", nullable = false, length = 20)
	private FieldType fieldType;

	@Column(nullable = false)
	private boolean required;

	@Embedded
	private ValidationRule validationRule;

	@Column(name = "display_order", nullable = false)
	private int displayOrder;

	protected ServiceInputField() {
	}

	public ServiceInputField(
			String fieldName,
			String label,
			FieldType fieldType,
			boolean required,
			ValidationRule validationRule,
			int displayOrder) {
		this.fieldName = fieldName;
		this.label = label;
		this.fieldType = fieldType;
		this.required = required;
		this.validationRule = validationRule;
		this.displayOrder = displayOrder;
	}

	public UUID getId() {
		return id;
	}

	public BillerService getBillerService() {
		return billerService;
	}

	public String getFieldName() {
		return fieldName;
	}

	public String getLabel() {
		return label;
	}

	public FieldType getFieldType() {
		return fieldType;
	}

	public boolean isRequired() {
		return required;
	}

	public ValidationRule getValidationRule() {
		return validationRule;
	}

	public int getDisplayOrder() {
		return displayOrder;
	}

	public void assignTo(BillerService billerService) {
		this.billerService = billerService;
	}
}
