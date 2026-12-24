-- Metric 2: report written (outbox_event.created_at) -> Redis summary updated (processed_at, set right after
-- the Redis write). Set @since / @until (UTC) to the window of one k6 run.
WITH d AS (
  SELECT TIMESTAMPDIFF(MICROSECOND, created_at, processed_at) / 1000 AS ms,
         PERCENT_RANK() OVER (ORDER BY TIMESTAMPDIFF(MICROSECOND, created_at, processed_at)) AS pr
  FROM outbox_event
  WHERE status = 'DONE' AND created_at >= @since AND created_at < @until
)
SELECT COUNT(*) AS events,
       ROUND(MAX(IF(pr <= 0.50, ms, NULL))) AS p50_ms,
       ROUND(MAX(IF(pr <= 0.95, ms, NULL))) AS p95_ms,
       ROUND(MAX(IF(pr <= 0.99, ms, NULL))) AS p99_ms,
       ROUND(MAX(ms)) AS max_ms
FROM d;
