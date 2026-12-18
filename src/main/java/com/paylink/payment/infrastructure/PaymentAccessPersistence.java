package com.paylink.payment.infrastructure;

import java.util.Optional;
import java.util.UUID;

import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Repository;

import com.paylink.payment.application.PaymentAccessRepository;
import com.paylink.payment.application.PaymentScope;

@Repository
public class PaymentAccessPersistence implements PaymentAccessRepository {
	private final JdbcTemplate db;

	public PaymentAccessPersistence(JdbcTemplate db) {
		this.db = db;
	}

	@Override
	public Optional<PaymentScope> findScope(UUID paymentId) {
		return db.query("""
				select i.account_id, q.agent_account_id
				from payment_idempotency i
				left join quote_snapshot q on q.consumed_by_payment_id = i.payment_id
				where i.payment_id = ?
				""", (rs, row) -> new PaymentScope(rs.getObject(1, UUID.class),
						rs.getObject(2, UUID.class)), paymentId).stream().findFirst();
	}
}
