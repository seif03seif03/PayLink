package com.paylink.catalog.domain;

import java.util.ArrayList;
import java.util.List;
import java.util.UUID;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.OneToMany;
import jakarta.persistence.Table;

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

	@OneToMany(mappedBy = "biller")
	private List<BillerService> services = new ArrayList<>();

	protected Biller() {
	}

	public Biller(String code, String name, boolean active) {
		this.code = code;
		this.name = name;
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
		return services;
	}

	public void addService(BillerService service) {
		services.add(service);
		service.assignTo(this);
	}
}
