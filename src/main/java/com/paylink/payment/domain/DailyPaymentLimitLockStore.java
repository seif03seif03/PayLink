package com.paylink.payment.domain;

import java.util.UUID;

/** Database-specific atomic creation of a per-account limit lock row. */
public interface DailyPaymentLimitLockStore {
	int createIfAbsent(UUID accountId);
}
