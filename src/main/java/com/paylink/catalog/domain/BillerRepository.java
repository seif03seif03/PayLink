package com.paylink.catalog.domain;

import java.util.List;
import java.util.Optional;
import java.util.UUID;

import org.springframework.data.jpa.repository.EntityGraph;
import org.springframework.data.jpa.repository.JpaRepository;

public interface BillerRepository extends JpaRepository<Biller, UUID> {

	boolean existsByCode(String code);

	@EntityGraph(attributePaths = "services")
	List<Biller> findAllByActiveTrueOrderByNameAsc();

	@EntityGraph(attributePaths = "services")
	Optional<Biller> findById(UUID id);

	Optional<Biller> findByCode(String code);

	List<Biller> findAllByOrderByNameAsc();
}
