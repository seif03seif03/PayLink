package com.paylink.payment.infrastructure;

import java.math.BigDecimal;
import java.time.Instant;
import java.util.Collection;
import java.util.UUID;

import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import com.paylink.payment.domain.DailyPaymentLimitReservation;
import com.paylink.payment.domain.PaymentLimitReservationStatus;

/** Persistence access for daily amount reservations. */
public interface DailyPaymentLimitReservationRepository
		extends JpaRepository<DailyPaymentLimitReservation, String> {
	@Query("SELECT COALESCE(SUM(reservation.billAmount), 0) "
			+ "FROM DailyPaymentLimitReservation reservation "
			+ "WHERE reservation.accountId = :accountId "
			+ "AND reservation.businessDayStart = :dayStart "
			+ "AND reservation.status IN :countedStatuses")
	BigDecimal sumCountedAmount(@Param("accountId") UUID accountId,
			@Param("dayStart") Instant dayStart,
			@Param("countedStatuses") Collection<PaymentLimitReservationStatus> countedStatuses);
}
