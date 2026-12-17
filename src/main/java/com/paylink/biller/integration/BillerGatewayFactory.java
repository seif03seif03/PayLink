package com.paylink.biller.integration;

import java.util.Collection;
import java.util.Locale;
import java.util.Map;
import java.util.stream.Collectors;

import org.springframework.stereotype.Component;

@Component
public class BillerGatewayFactory {

	private final Map<String, BillerGatewayAdapter> adapters;

	public BillerGatewayFactory(Collection<BillerGatewayAdapter> adapters) {
		this.adapters = adapters.stream()
				.flatMap(adapter -> adapter.billerCodes().stream()
						.map(code -> Map.entry(normalize(code), adapter)))
				.collect(Collectors.toUnmodifiableMap(Map.Entry::getKey, Map.Entry::getValue));
	}

	public BillerGateway forBiller(String billerCode) {
		BillerGatewayAdapter adapter = adapters.get(normalize(billerCode));
		if (adapter == null) {
			throw new BillerGatewayNotFoundException(billerCode);
		}
		return adapter;
	}

	private static String normalize(String billerCode) {
		if (billerCode == null || billerCode.isBlank()) {
			throw new IllegalArgumentException("billerCode must not be blank");
		}
		return billerCode.trim().toUpperCase(Locale.ROOT);
	}
}
