package com.paylink.catalog.api;

import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.Map;

public record CatalogInputValidationResult(boolean valid, Map<String, String> errors) {

	public CatalogInputValidationResult {
		errors = Collections.unmodifiableMap(new LinkedHashMap<>(errors));
	}
}
