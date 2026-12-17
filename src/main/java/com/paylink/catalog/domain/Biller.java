package com.paylink.catalog.domain;

import java.time.Instant;
import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.Locale;
import java.util.Objects;
import java.util.UUID;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.OrderBy;
import jakarta.persistence.OneToMany;
import jakarta.persistence.Table;
import org.hibernate.annotations.CreationTimestamp;
import org.hibernate.annotations.UpdateTimestamp;

@Entity
@Table(name = "biller")
public class Biller {

	@Id
	@GeneratedValue(strategy = GenerationType.UUID)
	private UUID id;

	@Column(nullable = false, length = 100, unique = true)
	private String code;

	@Column(nullable = false, length = 255)
	private String name;

	@Column(nullable = false)
	private boolean active;

	@CreationTimestamp
	@Column(name = "created_at", nullable = false, updatable = false)
	private Instant createdAt;

	@UpdateTimestamp
	@Column(name = "updated_at", nullable = false)
	private Instant updatedAt;

	@OneToMany(mappedBy = "biller")
	@OrderBy("name ASC")
	private List<BillerService> services = new ArrayList<>();

	protected Biller() {
	}

	public Biller(String code, String name, boolean active) {
		this.code = requireText(code, "code").toUpperCase(Locale.ROOT);
		this.name = requireText(name, "name");
		this.active = active;
	}

	public UUID getId() {
		return id;
	}

	public String getCode() {
		return code;
	}

	public String getName() {
		return name;
	}

	public boolean isActive() {
		return active;
	}

	public List<BillerService> getServices() {
		return Collections.unmodifiableList(new ArrayList<>(services));
	}

	public void addService(BillerService service) {
		Objects.requireNonNull(service, "service must not be null");
		if (service.getBiller() != null && service.getBiller() != this) {
			throw new IllegalArgumentException("service already belongs to another biller");
		}
		services.add(service);
		service.assignTo(this);
	}

	public void updateDetails(String name) {
		this.name = requireText(name, "name");
	}

	public void activate() {
		active = true;
	}

	public void deactivate() {
		active = false;
	}

	private static String requireText(String value, String fieldName) {
		if (value == null || value.isBlank()) {
			throw new IllegalArgumentException(fieldName + " must not be blank");
		}
		return value.trim();
	}
}
