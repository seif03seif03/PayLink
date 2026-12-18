package com.paylink.catalog.api;

import java.util.List;
import java.util.UUID;

public record BillerView(UUID id, String code, String name, List<BillerServiceView> services) {

	public BillerView {
		services = List.copyOf(services);
	}
}
