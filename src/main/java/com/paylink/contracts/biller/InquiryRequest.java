package com.paylink.contracts.biller;

import java.util.Map;
import java.util.UUID;

public record InquiryRequest(UUID serviceId, String billerCode, String serviceCode,
		Map<String, String> customerInputs) {
}
