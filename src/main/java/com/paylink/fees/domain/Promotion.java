package com.paylink.fees.domain;

import java.time.Instant;
import java.util.UUID;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.Id;
import jakarta.persistence.Table;

/** A biller promotion that waives the service fee during its effective window. */
@Entity
@Table(name = "promotion")
public class Promotion {
	@Id
	@GeneratedValue
	@Column(name = "id", nullable = false, updatable = false)
	private UUID id;

	@Column(name = "biller_id", nullable = false, updatable = false)
	private UUID billerId;

	@Column(name = "starts_at", nullable = false)
	private Instant startsAt;

	@Column(name = "ends_at", nullable = false)
	private Instant endsAt;

	@Column(name = "active", nullable = false)
	private boolean active;

	protected Promotion() {
	}

	public Promotion(UUID billerId, Instant startsAt, Instant endsAt, boolean active) {
		this.billerId = billerId;
		this.startsAt = startsAt;
		this.endsAt = endsAt;
		this.active = active;
	}

	public UUID getId() {
		return id;
	}

	public UUID getBillerId() {
		return billerId;
	}

	public Instant getStartsAt() {
		return startsAt;
	}

	public Instant getEndsAt() {
		return endsAt;
	}

	public boolean isActive() {
		return active;
	}

	public void deactivate() {
		active = false;
	}

	public void closeAt(Instant effectiveEnd) {
		if (effectiveEnd.isBefore(startsAt) || effectiveEnd.isAfter(endsAt)) {
			throw new IllegalArgumentException("effectiveEnd must be inside the current promotion window");
		}
		if (effectiveEnd.equals(startsAt)) {
			deactivate();
		} else {
			endsAt = effectiveEnd;
		}
	}
}
