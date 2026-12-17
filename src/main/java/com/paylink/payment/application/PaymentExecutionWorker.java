package com.paylink.payment.application;

import java.util.Set;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.Semaphore;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;

import com.paylink.payment.infrastructure.PaymentExecutionStore;

@Component
@ConditionalOnProperty(name = "paylink.execution.enabled", matchIfMissing = true)
class PaymentExecutionWorker {
	private static final Logger LOG = LoggerFactory.getLogger(PaymentExecutionWorker.class);
	private final Set<String> active = ConcurrentHashMap.newKeySet();
	private final Semaphore slots = new Semaphore(32);
	private final PaymentExecutionStore store;
	private final PaymentExecutionService service;

	PaymentExecutionWorker(PaymentExecutionStore store, PaymentExecutionService service) {
		this.store = store;
		this.service = service;
	}

	@Scheduled(fixedDelayString = "${paylink.execution.poll-delay:PT0.25S}")
	void poll() {
		for (String ref : store.due()) {
			if (!slots.tryAcquire()) {
				return;
			}
			if (!active.add(ref)) {
				slots.release();
				continue;
			}
			Thread.startVirtualThread(() -> {
				try {
					service.process(ref);
				} catch (RuntimeException failure) {
					LOG.error("Payment execution failed for {}", ref, failure);
					store.deferFailedClaim(ref);
				} finally {
					active.remove(ref);
					slots.release();
				}
			});
		}
	}
}
