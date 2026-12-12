package com.paylink;

import java.util.Map;

import org.springframework.boot.test.context.TestConfiguration;
import org.springframework.context.annotation.Bean;

import com.paylink.contracts.biller.BillerGatewayPort;
import com.paylink.contracts.biller.InquiryRequest;
import com.paylink.contracts.biller.InquiryResult;
import com.paylink.contracts.biller.PaymentSubmission;
import com.paylink.contracts.biller.ProviderOutcome;
import com.paylink.contracts.catalog.BillerCatalogPort;
import com.paylink.contracts.catalog.BillerServiceDefinition;

/** Test-only adapters that allow the application context to load before teammate adapters merge. */
@TestConfiguration(proxyBeanMethods = false)
public class PaylinkTestPorts {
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
}
