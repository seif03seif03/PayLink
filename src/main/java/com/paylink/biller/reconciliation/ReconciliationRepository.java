package com.paylink.biller.reconciliation;

import java.sql.Timestamp;
import java.time.Instant;
import java.time.LocalDate;
import java.util.List;
import java.util.Optional;
import java.util.UUID;

import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Repository;

@Repository
public class ReconciliationRepository {

	private final JdbcTemplate jdbcTemplate;

	public ReconciliationRepository(JdbcTemplate jdbcTemplate) {
		this.jdbcTemplate = jdbcTemplate;
	}

	public boolean createBatch(
			UUID batchId,
			String billerCode,
			LocalDate businessDate,
			String fileName,
			String fileHash,
			Instant receivedAt) {
		int inserted = jdbcTemplate.update(
				"""
				INSERT INTO reconciliation_batch (
					batch_id, biller_code, business_date, file_name, file_hash, status, received_at
				) VALUES (?, ?, ?, ?, ?, 'PROCESSING', ?)
				ON CONFLICT (biller_code, business_date, file_hash) DO NOTHING
				""",
				batchId,
				billerCode,
				businessDate,
				fileName,
				fileHash,
				Timestamp.from(receivedAt));
		return inserted == 1;
	}

	public void addLine(
			UUID lineId,
			UUID batchId,
			int lineNumber,
			ReconciliationLineResult line) {
		jdbcTemplate.update(
				"""
				INSERT INTO reconciliation_line (
					line_id, batch_id, line_number, payment_reference, biller_reference,
					biller_amount, settlement_status, result, difference_reason
				) VALUES (?, ?, ?, ?, ?, ?, ?, ?, ?)
				""",
				lineId,
				batchId,
				lineNumber,
				line.paymentReference(),
				line.billerReference(),
				line.billerAmount(),
				line.settlementStatus() == null ? null : line.settlementStatus().name(),
				line.result(),
				line.differenceReason());
	}

	public void completeBatch(UUID batchId, boolean hasDiscrepancies) {
		jdbcTemplate.update(
				"UPDATE reconciliation_batch SET status = ? WHERE batch_id = ?",
				hasDiscrepancies ? "REVIEW" : "COMPLETE",
				batchId);
	}

	public Optional<ReconciliationReport> findReport(UUID batchId) {
		List<ReconciliationReport> batches = jdbcTemplate.query(
				"""
				SELECT batch_id, biller_code, business_date
				FROM reconciliation_batch
				WHERE batch_id = ?
				""",
				(result, rowNumber) -> new ReconciliationReport(
						result.getObject("batch_id", UUID.class),
						result.getString("biller_code"),
						result.getObject("business_date", LocalDate.class),
						List.of()),
				batchId);
		if (batches.isEmpty()) {
			return Optional.empty();
		}

		ReconciliationReport batch = batches.get(0);
		return Optional.of(new ReconciliationReport(
				batch.batchId(),
				batch.billerCode(),
				batch.businessDate(),
				findLines(batchId)));
	}

	private List<ReconciliationLineResult> findLines(UUID batchId) {
		return jdbcTemplate.query(
				"""
				SELECT payment_reference, biller_reference, biller_amount,
					settlement_status, result, difference_reason
				FROM reconciliation_line
				WHERE batch_id = ?
				ORDER BY line_number
				""",
				(result, rowNumber) -> new ReconciliationLineResult(
						result.getString("payment_reference"),
						result.getString("biller_reference"),
						result.getBigDecimal("biller_amount"),
						result.getString("settlement_status") == null
								? null
								: SettlementStatus.valueOf(result.getString("settlement_status")),
						result.getString("result"),
						result.getString("difference_reason")),
				batchId);
	}
}
