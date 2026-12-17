package com.paylink;

import org.junit.jupiter.api.Test;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.context.annotation.Import;

@SpringBootTest(properties = {"spring.datasource.url=jdbc:h2:mem:paylink-application-tests",
		"spring.jpa.hibernate.ddl-auto=create-drop", "spring.flyway.enabled=false"})
@Import(PaylinkTestPorts.class)
class PaylinkApplicationTests {

	@Test
	void contextLoads() {
	}
}
