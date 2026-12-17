package com.paylink.biller.reconciliation;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;

import java.math.BigDecimal;

import org.junit.jupiter.api.Test;

class SettlementFileParserTest {

	private final SettlementFileParser parser = new SettlementFileParser();

	@Test
	void parsesExactDecimalAmountsAndExplicitStatuses() {
		var rows = parser.parse(
				"payment_reference,biller_reference,amount,status\r\n"
						+ "pay-1,bill-1,12.30,SETTLED\r\n");

		assertEquals(1, rows.size());
		assertEquals(new BigDecimal("12.30"), rows.get(0).billAmount());
		assertEquals(SettlementStatus.SETTLED, rows.get(0).status());
	}

	@Test
	void rejectsMalformedAndDuplicateReferences() {
		assertThrows(
				MalformedSettlementFileException.class,
				() -> parser.parse("payment_reference,biller_reference,amount,status\npay-1,bill,1.001,SETTLED"));
		assertThrows(
				MalformedSettlementFileException.class,
				() -> parser.parse(
						"payment_reference,biller_reference,amount,status\n"
								+ "pay-1,bill-1,1.00,SETTLED\n"
								+ "pay-1,bill-2,1.00,REFUSED"));
	}
}
