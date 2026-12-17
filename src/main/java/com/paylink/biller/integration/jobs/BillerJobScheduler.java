package com.paylink.biller.integration.jobs;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;

@Component
@ConditionalOnProperty(name = "paylink.biller-jobs.enabled", havingValue = "true")
public class BillerJobScheduler {

	private static final Logger LOGGER = LoggerFactory.getLogger(BillerJobScheduler.class);
	private final BillerJobService jobService;

	public BillerJobScheduler(BillerJobService jobService) {
		this.jobService = jobService;
	}

	@Scheduled(fixedDelayString = "${paylink.biller-jobs.poll-delay:1000}")
	public void processDueJobs() {
		try {
			jobService.processDueJobs(50);
		} catch (com.paylink.biller.integration.callback.PaymentResolutionUnavailableException exception) {
			LOGGER.error("Biller jobs are enabled but Payment Processing is not integrated", exception);
		}
	}
}
