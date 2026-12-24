# Load tests (k6)

Results and what they taught us: [docs/day18-notes.md](../docs/day18-notes.md) (Chinese).

```bash
docker compose up -d
./mvnw package -DskipTests
MALLPILOT_WORKER_IN_PROCESS=false java -jar mallpilot-api/target/mallpilot-api-0.1.0-SNAPSHOT.jar   # terminal 1
java -jar mallpilot-worker/target/mallpilot-worker-0.1.0-SNAPSHOT.jar                               # terminal 2

k6 run -e VUS=1000 loadtest/status-read.js                    # status read latency
k6 run -e RATE=600 loadtest/report-write.js                   # write throughput on one hot store
k6 run -e PROBES=40 -e READERS=200 loadtest/visible-latency.js
```

- Run each script once for about 20 s first: a cold JVM makes the first run look much slower.
- Summary update latency comes from the database: set `@since` / `@until` and run `summary-latency.sql`.
- Backlog catch-up: stop the worker, then `loadtest/backlog.sh`. It **clears reports and outbox events** in the local dev database.
- In `visible-latency.js`, browser B's 5 s polling is calculated from a random starting point, not run in a real browser.
- No k6 installed? On Linux: `docker run --rm --network host -v "$PWD/loadtest:/scripts" -w /scripts grafana/k6 run status-read.js`. On a Mac, `brew install k6`; `backlog.sh` uses the Docker form, so there Docker Desktop needs host networking enabled.
