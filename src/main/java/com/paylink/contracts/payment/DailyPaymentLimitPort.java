package com.paylink.contracts.payment;

import java.time.Instant;
import java.util.UUID;

import com.paylink.contracts.common.Money;

/** Payment-owned, atomic daily-limit reservations made before a wallet hold. */
public interface DailyPaymentLimitPort {
	boolean reserve(UUID accountId, String operationId, Money billAmount, Money dailyLimit,
			Instant businessDayStart, Instant nextBusinessDayStart);
	void release(String operationId);
	void commit(String operationId);
}
