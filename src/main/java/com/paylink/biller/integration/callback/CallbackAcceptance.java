package com.paylink.biller.integration.callback;

public record CallbackAcceptance(boolean duplicate, boolean paymentReferenceFound) {
}
