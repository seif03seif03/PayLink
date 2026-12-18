package com.paylink.contracts.catalog;

import java.util.List;
import java.util.UUID;
import com.paylink.contracts.common.Money;

/** Read model decoupled from catalog JPA entities. */
public record BillerServiceDefinition(UUID serviceId, String billerCode, String serviceCode,
		boolean active, Money minimumAmount, Money maximumAmount,
		List<InputFieldDefinition> inputFields) {
}
