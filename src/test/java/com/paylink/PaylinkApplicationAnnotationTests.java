package com.paylink;

import static org.junit.jupiter.api.Assertions.assertNotNull;

import org.junit.jupiter.api.Test;
import org.springframework.boot.autoconfigure.SpringBootApplication;

class PaylinkApplicationAnnotationTests {

	@Test
	void isConfiguredAsASpringBootApplication() {
		assertNotNull(PaylinkApplication.class.getAnnotation(SpringBootApplication.class));
	}
}
