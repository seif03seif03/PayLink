package com.paylink;

import org.junit.jupiter.api.Test;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.context.annotation.Import;

@SpringBootTest
@Import(PaylinkTestPorts.class)
class PaylinkApplicationTests {

	@Test
	void contextLoads() {
	}

}
