package com.paylink.contracts.wallet;

import java.util.UUID;

import com.paylink.contracts.common.Money;

public record WalletBalance(UUID walletId, Money available, Money held) {
}
