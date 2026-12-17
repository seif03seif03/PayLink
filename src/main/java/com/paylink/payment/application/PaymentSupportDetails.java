package com.paylink.payment.application;

import com.paylink.contracts.common.Money;

/** Financial details from the immutable quote consumed by the payment. */
public record PaymentSupportDetails(String billerCode, String serviceCode, Money billAmount,
		Money feeAmount, Money totalAmount) {
}
