package com.paylink;

import org.junit.jupiter.api.Test;
import org.springframework.boot.test.context.SpringBootTest;

@SpringBootTest(properties = {"spring.datasource.url=jdbc:h2:mem:paylink-application-tests",
		"spring.jpa.hibernate.ddl-auto=create-drop", "spring.flyway.enabled=false"})
class PaylinkApplicationTests {

	@Test
	void contextLoads() {
	}

}
