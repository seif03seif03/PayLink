package com.paylink.contracts.wallet;

import java.util.UUID;

public record HoldResult(UUID holdId, boolean held, String rejectionReason) {
	public static HoldResult rejected(String reason) {
		return new HoldResult(null, false, reason);
	}
}
