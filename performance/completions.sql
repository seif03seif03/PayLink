-- Supply -v start=<measured_start_utc>; default workload uses accounts 4001..10001.
COPY (
WITH settings AS (SELECT :'start'::timestamptz AS start_at),
cohort AS (SELECT md5('acct-'||n)::uuid AS id FROM generate_series(4001,10001) n),
events AS (
  SELECT floor(extract(epoch FROM (h.changed_at - s.start_at)))::integer AS second,
         count(*) AS all_completed,
         count(*) FILTER (WHERE c.id IS NOT NULL) AS measured_cohort_completed
  FROM payment_execution_history h
  JOIN payment_execution e ON e.payment_id = h.payment_id
  LEFT JOIN cohort c ON c.id = e.account_id
  CROSS JOIN settings s
  WHERE h.status = 'COMPLETED' AND h.changed_at >= s.start_at
    AND h.changed_at < s.start_at + interval '60 seconds'
  GROUP BY 1
)
SELECT n AS second, coalesce(e.all_completed,0) AS all_completed,
       coalesce(e.measured_cohort_completed,0) AS measured_cohort_completed
FROM generate_series(0,59) n LEFT JOIN events e ON e.second=n ORDER BY n
) TO STDOUT WITH CSV HEADER;
