package com.paylink.payment.infrastructure;

import java.util.Optional;
import java.util.UUID;

import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Repository;

import com.paylink.contracts.common.Money;
import com.paylink.payment.application.PaymentSupportDetails;
import com.paylink.payment.application.PaymentSupportDetailsRepository;

@Repository
public class PaymentSupportDetailsPersistence implements PaymentSupportDetailsRepository {
	private final JdbcTemplate db;

	public PaymentSupportDetailsPersistence(JdbcTemplate db) {
		this.db = db;
	}

	@Override
	public Optional<PaymentSupportDetails> findByPaymentId(UUID paymentId) {
		return db.query("""
				select biller_code, service_code, bill_amount, fee_amount, total_amount
				from quote_snapshot where consumed_by_payment_id = ?
				""", (rs, row) -> new PaymentSupportDetails(rs.getString(1), rs.getString(2),
						Money.of(rs.getBigDecimal(3)), Money.of(rs.getBigDecimal(4)),
						Money.of(rs.getBigDecimal(5))), paymentId).stream().findFirst();
	}
}
