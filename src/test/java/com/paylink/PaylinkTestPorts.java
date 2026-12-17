package com.paylink;

import java.util.Map;
import java.time.Instant;
import java.util.UUID;

import org.springframework.boot.test.context.TestConfiguration;
import org.springframework.context.annotation.Bean;

import com.paylink.contracts.biller.BillerGatewayPort;
import com.paylink.contracts.biller.InquiryRequest;
import com.paylink.contracts.biller.InquiryResult;
import com.paylink.contracts.biller.PaymentSubmission;
import com.paylink.contracts.biller.ProviderOutcome;
import com.paylink.contracts.account.AccountPort;
import com.paylink.contracts.account.AccountSnapshot;
import com.paylink.contracts.account.AccountStatus;
import com.paylink.contracts.account.VerificationLevel;
import com.paylink.contracts.catalog.BillerCatalogPort;
import com.paylink.contracts.catalog.BillerServiceDefinition;
import com.paylink.contracts.wallet.CaptureFundsCommand;
import com.paylink.contracts.wallet.HoldFundsCommand;
import com.paylink.contracts.wallet.HoldResult;
import com.paylink.contracts.wallet.ReleaseFundsCommand;
import com.paylink.contracts.wallet.WalletBalance;
import com.paylink.contracts.wallet.WalletPort;

/** Test-only adapters that allow the application context to load before teammate adapters merge. */
@TestConfiguration(proxyBeanMethods = false)
public class PaylinkTestPorts {
	@Bean
	AccountPort testAccountPort() {
		return new AccountPort() {
			@Override
			public AccountSnapshot findRequired(UUID accountId) {
				return new AccountSnapshot(accountId, AccountStatus.ACTIVE,
						VerificationLevel.BASIC, null);
			}

			@Override
			public void blockUntil(UUID accountId, Instant blockedUntil, String reason,
					String operationId) {
				throw new UnsupportedOperationException("test account port is not configured");
			}
		};
	}

	@Bean
	BillerCatalogPort testBillerCatalogPort() {
		return new BillerCatalogPort() {
			@Override
			public BillerServiceDefinition findActiveService(String billerCode, String serviceCode) {
				throw new UnsupportedOperationException("test catalog port is not configured");
			}

			@Override
			public void validateInputs(BillerServiceDefinition service,
					Map<String, String> customerInputs) {
				throw new UnsupportedOperationException("test catalog port is not configured");
			}
		};
	}

	@Bean
	BillerGatewayPort testBillerGatewayPort() {
		return new BillerGatewayPort() {
			@Override
			public InquiryResult inquire(InquiryRequest request) {
				throw new UnsupportedOperationException("test biller gateway is not configured");
			}

			@Override
			public ProviderOutcome submit(PaymentSubmission submission) {
				throw new UnsupportedOperationException("test biller gateway is not configured");
			}

			@Override
			public ProviderOutcome queryStatus(String paymentReference) {
				throw new UnsupportedOperationException("test biller gateway is not configured");
			}
		};
	}

	@Bean
	WalletPort testWalletPort() {
		return new WalletPort() {
			@Override
			public WalletBalance balanceOf(UUID accountId) {
				throw new UnsupportedOperationException("test wallet port is not configured");
			}

			@Override
			public HoldResult hold(HoldFundsCommand command) {
				throw new UnsupportedOperationException("test wallet port is not configured");
			}

			@Override
			public void capture(CaptureFundsCommand command) {
				throw new UnsupportedOperationException("test wallet port is not configured");
			}

			@Override
			public void release(ReleaseFundsCommand command) {
				throw new UnsupportedOperationException("test wallet port is not configured");
			}
		};
	}
}
