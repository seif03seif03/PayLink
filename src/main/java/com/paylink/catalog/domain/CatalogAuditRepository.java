package com.paylink.catalog.domain;

import java.util.UUID;

import org.springframework.data.jpa.repository.JpaRepository;

public interface CatalogAuditRepository extends JpaRepository<CatalogAuditRecord, UUID> {
}
