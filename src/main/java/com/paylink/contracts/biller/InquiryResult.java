package com.paylink.contracts.biller;

import com.paylink.contracts.common.Money;

public record InquiryResult(Money billAmount, String providerInquiryReference) {
}
