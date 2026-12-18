package com.paylink.catalog.api;

import java.util.List;
import java.util.Map;
import java.util.UUID;

public interface BillerCatalogPort {

	List<BillerView> listAvailableBillers();

	BillerView getAvailableBiller(UUID billerId);

	CatalogInputValidationResult validateInputs(UUID serviceId, Map<String, String> values);
}
