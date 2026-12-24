#!/usr/bin/env bash
# Backlog catch-up (metrics 5 and 6). Run from the repo root with docker compose up, the api running with
# MALLPILOT_WORKER_IN_PROCESS=false, the worker jar built, and NO worker running.
# Clears reports and outbox events in the local dev database first.
set -euo pipefail
cd "$(dirname "$0")/.."

sql()   { docker exec -i mallpilot-mysql mysql -umallpilot -pmallpilot mallpilot -Nse "$1" 2>/dev/null; }
redis() { docker exec mallpilot-redis redis-cli "$@"; }
events() { sql "SELECT COUNT(*) FROM outbox_event WHERE status = '$1'"; }

sql "DELETE FROM outbox_event; DELETE FROM queue_report;"
for s in S01 S02 S03 S04 S05 S06 S07 S08; do redis del "queue:latest:$s" >/dev/null; done

docker run --rm --network host -v "$PWD/loadtest:/scripts" -w /scripts grafana/k6 run -q -e RUN_ID="$(date +%s)" backlog.js
echo "before the worker starts: reports=$(sql 'SELECT COUNT(*) FROM queue_report') NEW=$(events NEW)"

started=$(date +%s%3N)
java -jar mallpilot-worker/target/mallpilot-worker-*.jar > /tmp/mallpilot-worker.log 2>&1 &
worker=$!
trap 'kill $worker 2>/dev/null || true' EXIT
for _ in $(seq 600); do [ "$(events NEW)" = 0 ] && break; sleep 0.1; done
echo "worker process start -> backlog empty: $(( $(date +%s%3N) - started )) ms (includes JVM start)"
grep -h "outbox batch" /tmp/mallpilot-worker.log | sed 's/.*outbox batch/outbox batch/'

echo "after: reports=$(sql 'SELECT COUNT(*) FROM queue_report') DONE=$(events DONE) NEW=$(events NEW) FAILED=$(events FAILED)"
bad=0
for s in S01 S02 S03 S04 S05 S06 S07 S08; do
  db=$(sql "SELECT id FROM queue_report WHERE store_id = '$s' ORDER BY reported_at DESC, id DESC LIMIT 1")
  [ "$db" = "$(redis hget "queue:latest:$s" reportId)" ] || { echo "MISMATCH $s"; bad=1; }
done
[ $bad = 0 ] && echo "Redis matches MySQL for all 8 stores"
exit $bad
