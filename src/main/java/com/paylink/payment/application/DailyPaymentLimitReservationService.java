package com.paylink.payment.application;

import java.math.BigDecimal;
import java.time.Instant;
import java.util.List;
import java.util.Objects;
import java.util.UUID;

import jakarta.persistence.EntityManager;

import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import com.paylink.contracts.common.Money;
import com.paylink.contracts.payment.DailyPaymentLimitPort;
import com.paylink.payment.domain.DailyPaymentLimitLockRepository;
import com.paylink.payment.domain.DailyPaymentLimitReservation;
import com.paylink.payment.domain.PaymentLimitReservationStatus;
import com.paylink.payment.infrastructure.DailyPaymentLimitReservationRepository;

/** Atomically reserves and settles account daily capacity before wallet operations. */
@Service
public class DailyPaymentLimitReservationService implements DailyPaymentLimitPort {
	private static final List<PaymentLimitReservationStatus> COUNTED_STATUSES = List.of(
			PaymentLimitReservationStatus.RESERVED, PaymentLimitReservationStatus.COMMITTED);

	private final DailyPaymentLimitReservationRepository reservationRepository;
	private final DailyPaymentLimitLockRepository lockRepository;
	private final EntityManager entityManager;

	public DailyPaymentLimitReservationService(
			DailyPaymentLimitReservationRepository reservationRepository,
			DailyPaymentLimitLockRepository lockRepository, EntityManager entityManager) {
		this.entityManager = Objects.requireNonNull(entityManager);
		this.reservationRepository = Objects.requireNonNull(reservationRepository,
				"reservationRepository must not be null");
		this.lockRepository = Objects.requireNonNull(lockRepository,
				"lockRepository must not be null");
	}

	@Override
	@Transactional
	public boolean reserve(UUID accountId, String operationId, Money billAmount, Money dailyLimit,
			Instant businessDayStart, Instant nextBusinessDayStart) {
		Objects.requireNonNull(accountId, "accountId must not be null");
		requireOperationId(operationId);
		Money amount = Objects.requireNonNull(billAmount, "billAmount must not be null");
		Money limit = Objects.requireNonNull(dailyLimit, "dailyLimit must not be null");
		Instant dayStart = Objects.requireNonNull(businessDayStart,
				"businessDayStart must not be null");
		Instant dayEnd = Objects.requireNonNull(nextBusinessDayStart,
				"nextBusinessDayStart must not be null");
		if (amount.amount().signum() <= 0 || limit.amount().signum() <= 0
				|| !dayStart.isBefore(dayEnd)) {
			throw new IllegalArgumentException("daily limit reservation values are invalid");
		}

		lockAccount(accountId);
		DailyPaymentLimitReservation existing = reservationRepository.findById(operationId)
				.orElse(null);
		if (existing != null) {
			validateReplay(existing, accountId, amount, dayStart, dayEnd);
			return existing.getStatus() != PaymentLimitReservationStatus.RELEASED;
		}

		BigDecimal usedAmount = reservationRepository.sumCountedAmount(accountId, dayStart,
				COUNTED_STATUSES);
		if (usedAmount.add(amount.amount()).compareTo(limit.amount()) > 0) {
			return false;
		}
		reservationRepository.saveAndFlush(new DailyPaymentLimitReservation(operationId,
				accountId, amount, dayStart, dayEnd));
		return true;
	}

	@Override
	@Transactional
	public void release(String operationId) {
		requireOperationId(operationId);
		DailyPaymentLimitReservation existing = reservationRepository.findById(operationId)
				.orElse(null);
		if (existing == null) {
			return;
		}
		lockAndRefresh(existing);
		if (existing.getStatus() == PaymentLimitReservationStatus.RESERVED) {
			existing.release();
			reservationRepository.flush();
		}
	}

	@Override
	@Transactional
	public void commit(String operationId) {
		requireOperationId(operationId);
		DailyPaymentLimitReservation existing = reservationRepository.findById(operationId)
				.orElseThrow(() -> new IllegalArgumentException("daily limit reservation not found"));
		lockAndRefresh(existing);
		existing.commit();
		reservationRepository.flush();
	}

	private void lockAndRefresh(DailyPaymentLimitReservation reservation) {
		lockAccount(reservation.getAccountId());
		// A second findById would return the state cached before we acquired the account lock.
		entityManager.refresh(reservation);
	}

	private void lockAccount(UUID accountId) {
		lockRepository.createIfAbsent(accountId);
		lockRepository.lockForAccount(accountId).orElseThrow(
				() -> new IllegalStateException("Could not acquire daily limit account lock"));
	}

	private static void validateReplay(DailyPaymentLimitReservation reservation, UUID accountId,
			Money amount, Instant dayStart, Instant dayEnd) {
		if (!reservation.getAccountId().equals(accountId)
				|| !reservation.getBillAmount().equals(amount)
				|| !reservation.getBusinessDayStart().equals(dayStart)
				|| !reservation.getBusinessDayEnd().equals(dayEnd)) {
			throw new IllegalArgumentException("operationId was reused with different limit data");
		}
	}

	private static void requireOperationId(String operationId) {
		if (operationId == null || operationId.isBlank() || operationId.length() > 100) {
			throw new IllegalArgumentException("operationId must contain 1 to 100 characters");
		}
	}
}
