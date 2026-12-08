package com.paylink.catalog.domain;

import java.math.BigDecimal;
import java.util.ArrayList;
import java.util.List;
import java.util.UUID;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.FetchType;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.JoinColumn;
import jakarta.persistence.ManyToOne;
import jakarta.persistence.OneToMany;
import jakarta.persistence.Table;

@Entity
@Table(name = "biller_service")
public class BillerService {

	@Id
	@GeneratedValue(strategy = GenerationType.UUID)
	private UUID id;

	@ManyToOne(fetch = FetchType.LAZY, optional = false)
	@JoinColumn(name = "biller_id", nullable = false)
	private Biller biller;

	@Column(name = "service_code", nullable = false, length = 100)
	private String serviceCode;

	@Column(nullable = false, length = 255)
	private String name;

	@Column(name = "min_amount", nullable = false, precision = 12, scale = 2)
	private BigDecimal minimumAmount;

	@Column(name = "max_amount", nullable = false, precision = 12, scale = 2)
	private BigDecimal maximumAmount;

	@Column(nullable = false)
	private boolean active;

	@OneToMany(mappedBy = "billerService")
	private List<ServiceInputField> inputFields = new ArrayList<>();

	protected BillerService() {
	}

	public BillerService(
			String serviceCode,
			String name,
			BigDecimal minimumAmount,
			BigDecimal maximumAmount,
			boolean active) {
		this.serviceCode = serviceCode;
		this.name = name;
		this.minimumAmount = minimumAmount;
		this.maximumAmount = maximumAmount;
		this.active = active;
	}

	public UUID getId() {
		return id;
	}

	public Biller getBiller() {
		return biller;
	}

	public String getServiceCode() {
		return serviceCode;
	}

	public String getName() {
		return name;
	}

	public BigDecimal getMinimumAmount() {
		return minimumAmount;
	}

	public BigDecimal getMaximumAmount() {
		return maximumAmount;
	}

	public boolean isActive() {
		return active;
	}

	public List<ServiceInputField> getInputFields() {
		return inputFields;
	}

	public void assignTo(Biller biller) {
		this.biller = biller;
	}

	public void addInputField(ServiceInputField inputField) {
		inputFields.add(inputField);
		inputField.assignTo(this);
	}
}
