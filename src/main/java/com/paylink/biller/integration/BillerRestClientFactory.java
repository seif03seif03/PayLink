package com.paylink.biller.integration;

import java.net.http.HttpClient;
import java.time.Duration;

import org.springframework.http.client.JdkClientHttpRequestFactory;
import org.springframework.web.client.RestClient;

public final class BillerRestClientFactory {

	private static final Duration REQUEST_TIMEOUT = Duration.ofSeconds(10);

	private BillerRestClientFactory() {
	}

	public static RestClient create(String baseUrl) {
		HttpClient httpClient = HttpClient.newBuilder()
				.connectTimeout(REQUEST_TIMEOUT)
				.build();
		JdkClientHttpRequestFactory requestFactory = new JdkClientHttpRequestFactory(httpClient);
		requestFactory.setReadTimeout(REQUEST_TIMEOUT);
		return RestClient.builder()
				.baseUrl(baseUrl)
				.requestFactory(requestFactory)
				.build();
	}
}
