package com.paylink.contracts.ledger;

/** Financial event represented by an immutable ledger entry. */
public enum LedgerEntryType {
	TOP_UP,
	HOLD,
	CAPTURE,
	BILLER_SETTLEMENT,
	RELEASE,
	REFUND,
	PAYLINK_FEE_INCOME,
	AGENT_COMMISSION,
	AGENT_CASH_TRANSFER,
	REVERSAL,
	LEGACY_IMPORT
}
