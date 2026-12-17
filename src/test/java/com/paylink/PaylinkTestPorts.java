package com.paylink;

import java.time.Instant;
import java.util.UUID;

import org.springframework.boot.test.context.TestConfiguration;
import org.springframework.context.annotation.Bean;

import com.paylink.contracts.account.AccountPort;
import com.paylink.contracts.account.AccountSnapshot;
import com.paylink.contracts.account.AccountStatus;
import com.paylink.contracts.account.VerificationLevel;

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


}
