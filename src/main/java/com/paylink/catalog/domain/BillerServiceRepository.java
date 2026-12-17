package com.paylink.catalog.domain;

import java.util.List;
import java.util.Optional;
import java.util.UUID;

import org.springframework.data.jpa.repository.EntityGraph;
import org.springframework.data.jpa.repository.JpaRepository;

public interface BillerServiceRepository extends JpaRepository<BillerService, UUID> {

	@EntityGraph(attributePaths = {"biller", "inputFields"})
	List<BillerService> findAllByBillerIdAndActiveTrueOrderByNameAsc(UUID billerId);

	@EntityGraph(attributePaths = {"biller", "inputFields"})
	Optional<BillerService> findByIdAndBillerId(UUID id, UUID billerId);

	@EntityGraph(attributePaths = {"biller", "inputFields"})
	Optional<BillerService> findByBillerCodeAndServiceCode(String billerCode, String serviceCode);

	boolean existsByBillerIdAndServiceCode(UUID billerId, String serviceCode);
}
