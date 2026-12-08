package com.paylink.catalog.domain;

import java.util.List;
import java.util.UUID;

import org.springframework.data.jpa.repository.JpaRepository;

public interface BillerRepository extends JpaRepository<Biller, UUID> {

	boolean existsByCode(String code);

	List<Biller> findAllByActiveTrue();
}
