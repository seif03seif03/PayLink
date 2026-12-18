package com.paylink;

import static org.junit.jupiter.api.Assertions.assertEquals;

import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.beans.factory.annotation.Qualifier;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.context.annotation.Import;
import org.springframework.web.bind.annotation.RequestMethod;
import org.springframework.web.servlet.mvc.method.annotation.RequestMappingHandlerMapping;

@SpringBootTest
@Import(PaylinkTestPorts.class)
class PaylinkApplicationTests {
	@Autowired
	@Qualifier("requestMappingHandlerMapping")
	private RequestMappingHandlerMapping mappings;

	@Test
	void contextLoads() {
	}

	@Test
	void paymentSubmissionUsesTheAccountBasedControllerOnly() {
		var handlers = mappings.getHandlerMethods().entrySet().stream()
				.filter(entry -> entry.getKey().getPatternValues().contains("/api/payments"))
				.filter(entry -> entry.getKey().getMethodsCondition().getMethods().contains(RequestMethod.POST))
				.map(entry -> entry.getValue().getBeanType()).toList();
		assertEquals(java.util.List.of(com.paylink.payment.api.PaymentController.class), handlers);
	}

}
