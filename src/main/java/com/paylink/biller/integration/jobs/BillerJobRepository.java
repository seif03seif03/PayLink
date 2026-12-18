package com.paylink.biller.integration.jobs;

import java.sql.Timestamp;
import java.time.Instant;
import java.util.List;
import java.util.UUID;

import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Repository;
import org.springframework.transaction.annotation.Transactional;

@Repository
public class BillerJobRepository {

	private final JdbcTemplate jdbcTemplate;

	public BillerJobRepository(JdbcTemplate jdbcTemplate) {
		this.jdbcTemplate = jdbcTemplate;
	}

	public void enqueue(
			UUID jobId,
			BillerJobType jobType,
			String billerCode,
			String paymentReference,
			int attemptNumber,
			Instant runAt,
			String payload) {
		jdbcTemplate.update(
				"""
				INSERT INTO biller_job (
					job_id, job_type, biller_code, payment_reference, attempt_number,
					run_at, status, payload
				) VALUES (?, ?, ?, ?, ?, ?, 'SCHEDULED', ?)
				ON CONFLICT (payment_reference, job_type, attempt_number) DO NOTHING
				""",
				jobId,
				jobType.name(),
				billerCode,
				paymentReference,
				attemptNumber,
				Timestamp.from(runAt),
				payload);
	}

	@Transactional
	public List<BillerJobRecord> claimDue(Instant now, int limit) {
		return jdbcTemplate.query(
				"""
				WITH due_jobs AS (
					SELECT job_id
					FROM biller_job
					WHERE status = 'SCHEDULED' AND run_at <= ?
					ORDER BY run_at, job_id
					FOR UPDATE SKIP LOCKED
					LIMIT ?
				)
				UPDATE biller_job AS job
				SET status = 'CLAIMED', claimed_at = ?
				FROM due_jobs
				WHERE job.job_id = due_jobs.job_id
				RETURNING job.job_id, job.job_type, job.biller_code,
					job.payment_reference, job.attempt_number, job.run_at, job.payload
				""",
				(result, rowNumber) -> new BillerJobRecord(
						result.getObject("job_id", UUID.class),
						BillerJobType.valueOf(result.getString("job_type")),
						result.getString("biller_code"),
						result.getString("payment_reference"),
						result.getInt("attempt_number"),
						result.getTimestamp("run_at").toInstant(),
						result.getString("payload")),
				Timestamp.from(now),
				limit,
				Timestamp.from(now));
	}

	public void markCompleted(UUID jobId) {
		jdbcTemplate.update(
				"UPDATE biller_job SET status = 'COMPLETED' WHERE job_id = ? AND status = 'CLAIMED'",
				jobId);
	}

	public void markFailed(UUID jobId, String reason) {
		jdbcTemplate.update(
				"""
				UPDATE biller_job
				SET status = 'FAILED', last_error = ?
				WHERE job_id = ? AND status = 'CLAIMED'
				""",
				reason,
				jobId);
	}
}
