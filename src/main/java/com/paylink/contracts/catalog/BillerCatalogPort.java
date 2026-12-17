package com.paylink.contracts.catalog;

import java.util.Map;

/** Owned and implemented by Biller Catalog. */
public interface BillerCatalogPort {
	BillerServiceDefinition findActiveService(String billerCode, String serviceCode);
	void validateInputs(BillerServiceDefinition service, Map<String, String> customerInputs);
}
