package com.paylink.wallet;

import java.util.UUID;
import jakarta.persistence.Entity;
import jakarta.persistence.Id;
import jakarta.persistence.Table;

/** Schema mapping for payment identities shared by legacy and current payment flows. */
@Entity
@Table(name = "wallet_payment_reference")
class WalletPaymentReferenceEntity {
	@Id
	private UUID paymentId;

	protected WalletPaymentReferenceEntity() { }
}
