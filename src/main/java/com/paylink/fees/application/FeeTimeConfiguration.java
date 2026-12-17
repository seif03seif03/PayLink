package com.paylink.fees.application;

import java.time.Clock;

import org.springframework.boot.autoconfigure.condition.ConditionalOnMissingBean;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

/** Supplies the system clock used for effective-dated fee configuration. */
@Configuration(proxyBeanMethods = false)
public class FeeTimeConfiguration {
	@Bean
	@ConditionalOnMissingBean(Clock.class)
	public Clock applicationClock() {
		return Clock.systemUTC();
	}
}
