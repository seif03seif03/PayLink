package com.paylink.biller.reconciliation;

import java.util.Locale;

public enum SettlementStatus {
	SETTLED,
	REFUSED,
	NOT_RECEIVED;

	public static SettlementStatus parse(String value) {
		try {
			return valueOf(value.trim().toUpperCase(Locale.ROOT));
		} catch (IllegalArgumentException exception) {
			throw new MalformedSettlementFileException("Unsupported settlement status: " + value, exception);
		}
	}
}
