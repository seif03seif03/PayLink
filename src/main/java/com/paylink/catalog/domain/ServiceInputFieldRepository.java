package com.paylink.catalog.domain;

import java.util.UUID;

import org.springframework.data.jpa.repository.JpaRepository;

public interface ServiceInputFieldRepository extends JpaRepository<ServiceInputField, UUID> {
}
