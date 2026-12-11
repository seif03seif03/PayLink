package com.paylink.catalog.domain;

import java.math.BigDecimal;
import java.time.Instant;
import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.Locale;
import java.util.Objects;
import java.util.UUID;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.FetchType;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.JoinColumn;
import jakarta.persistence.ManyToOne;
import jakarta.persistence.OrderBy;
import jakarta.persistence.OneToMany;
import jakarta.persistence.Table;
import org.hibernate.annotations.CreationTimestamp;
import org.hibernate.annotations.UpdateTimestamp;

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

	@CreationTimestamp
	@Column(name = "created_at", nullable = false, updatable = false)
	private Instant createdAt;

	@UpdateTimestamp
	@Column(name = "updated_at", nullable = false)
	private Instant updatedAt;

	@OneToMany(mappedBy = "billerService")
	@OrderBy("displayOrder ASC")
	private List<ServiceInputField> inputFields = new ArrayList<>();

	protected BillerService() {
	}

	public BillerService(
			String serviceCode,
			String name,
			BigDecimal minimumAmount,
			BigDecimal maximumAmount,
			boolean active) {
		this.serviceCode = requireText(serviceCode, "serviceCode").toUpperCase(Locale.ROOT);
		this.name = requireText(name, "name");
		updateAmountRange(minimumAmount, maximumAmount);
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
		return Collections.unmodifiableList(new ArrayList<>(inputFields));
	}

	public void assignTo(Biller biller) {
		Objects.requireNonNull(biller, "biller must not be null");
		if (this.biller != null && this.biller != biller) {
			throw new IllegalArgumentException("service already belongs to another biller");
		}
		this.biller = biller;
	}

	public void addInputField(ServiceInputField inputField) {
		Objects.requireNonNull(inputField, "inputField must not be null");
		if (inputField.getBillerService() != null && inputField.getBillerService() != this) {
			throw new IllegalArgumentException("input field already belongs to another service");
		}
		inputFields.add(inputField);
		inputField.assignTo(this);
	}

	public void updateDetails(String name, BigDecimal minimumAmount, BigDecimal maximumAmount) {
		String normalizedName = requireText(name, "name");
		updateAmountRange(minimumAmount, maximumAmount);
		this.name = normalizedName;
	}

	public void activate() {
		active = true;
	}

	public void deactivate() {
		active = false;
	}

	private void updateAmountRange(BigDecimal minimum, BigDecimal maximum) {
		Objects.requireNonNull(minimum, "minimumAmount must not be null");
		Objects.requireNonNull(maximum, "maximumAmount must not be null");
		if (minimum.signum() < 0 || maximum.signum() < 0) {
			throw new IllegalArgumentException("service amounts must not be negative");
		}
		if (minimum.stripTrailingZeros().scale() > 2 || maximum.stripTrailingZeros().scale() > 2) {
			throw new IllegalArgumentException("service amounts support at most two decimal places");
		}
		if (minimum.compareTo(maximum) > 0) {
			throw new IllegalArgumentException("minimumAmount must not exceed maximumAmount");
		}
		BigDecimal normalizedMinimum = minimum.setScale(2);
		BigDecimal normalizedMaximum = maximum.setScale(2);
		if (normalizedMinimum.precision() > 12 || normalizedMaximum.precision() > 12) {
			throw new IllegalArgumentException("service amounts exceed the supported precision");
		}
		this.minimumAmount = normalizedMinimum;
		this.maximumAmount = normalizedMaximum;
	}

	private static String requireText(String value, String fieldName) {
		if (value == null || value.isBlank()) {
			throw new IllegalArgumentException(fieldName + " must not be blank");
		}
		return value.trim();
	}
}
