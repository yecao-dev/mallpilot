# MallPilot

**A time-boxed trip planner for one shopping mall (Bellevue Square, WA).**

Tell it "I have 70 minutes: try headphones, then eat, and be out by 3:10." MallPilot picks which store to visit for each need, orders the stops, and draws the walking route on a map of the mall's three floors. Mid-trip, if someone reports a 30-minute line at your restaurant, it replans from where you are standing, swaps in another restaurant, and tells you how many minutes you'll have left when you reach the exit.

Why not just ask a chatbot? A general model doesn't know which corridors connect, which way the escalators run, when each store closes, or where the lines are right now. MallPilot computes routes and times with deterministic code; the LLM only turns a sentence into a structured request.

**Live demo: https://mallpilot-34-169-105-219.nip.io** (pick a time limit and your stores, then hit Start the run. To see a replan, tap a store in a second window and report a 30+ line)

> Status: **in progress** (started 2026-12-07). Working now: clickable floor map with a step-by-step walk-through, a game layer on top of the planner (each store is a stage, stars for getting out on time), route solver, quick start plus the full trip form and presets, live queue reports through a transactional outbox, standalone worker, Claude sentence parsing, the two-browser "report → replan" demo, reliability tests, k6 load tests, and a live deployment on one 2 GB Google Cloud server (sentence input is off there until an API key is set). Next: parser eval with a real key.

## Architecture

```
mallpilot/
├── mallpilot-core      Plain Java: floor graph, CSV loading, route solver (no Spring, fast tests)
├── mallpilot-common    Shared by api + worker: MyBatis-Plus entities/mappers, Redis Lua scripts
├── mallpilot-api       Spring Boot: REST API, report transaction, Claude parsing, rate limiting
├── mallpilot-worker    Spring Boot: polls the transactional outbox, updates Redis summaries
├── web/                React + TypeScript page (Vite)
├── deploy/             Dockerfiles, one-server Docker Compose setup and install script
├── data/bellevue/      nodes.csv, edges.csv, stores.csv (the map the app shows)
├── data/test-mall/     a small made-up mall that only the tests use
└── docker-compose.yml  MySQL 8.4 + Redis 7.4
```

**Data flow for queue reports:** `POST /api/reports` writes `queue_report` + `outbox_event` in one transaction → worker claims events with `FOR UPDATE SKIP LOCKED` → recomputes the latest report per store from MySQL → writes it to Redis with a Lua compare-and-set → `GET /api/mall/status` reads Redis.

## Tech stack

Java 21 · Spring Boot 3.5 · MySQL 8.4 · Flyway · MyBatis-Plus · Redis 7 (Lua) · React + TypeScript + SVG (Vite) · JUnit 5 · Testcontainers · Claude API tool use · k6

## Run locally

Prerequisites: JDK 21, Node 20+, and Docker Desktop.

```bash
docker compose up -d                     # MySQL + Redis
./mvnw install -DskipTests               # build all modules
./mvnw -pl mallpilot-api spring-boot:run # Flyway creates tables, CSV map data is imported
cd web && npm install && npm run dev     # http://localhost:5173 (proxies /api to :8080)
```

The api runs the outbox worker in-process by default. To run it as its own process:

```bash
MALLPILOT_WORKER_IN_PROCESS=false ./mvnw -pl mallpilot-api spring-boot:run
./mvnw -pl mallpilot-worker spring-boot:run
```

Run the tests: `./mvnw test` (integration tests start MySQL and Redis with Testcontainers, so Docker must be running).

Sentence input ("Try headphones, then eat, leave by 7pm") needs `ANTHROPIC_API_KEY` on the api; without it the form and presets work as before. The parser eval runs only when the key is set: `./mvnw -pl mallpilot-api test -Dtest=ClaudeParserEvalTest`.

### Try the 60-second demo

1. Browser B: under *Or try an example*, click **70 minutes: headphones, then food** → Stage 1 Apple, Stage 2 Nordstrom Grill, 5 min to spare, 3 stars. (The start screen opens on the same trip: 70 min, Electronics, then Food.)
2. Browser B: press **Go ▶** under the map to walk your player to Apple, then **Done here! ⭐** to clear Stage 1.
3. Browser A (another window or profile): open **Level 2**, tap **Nordstrom Grill** on the map and tap **30+ min** on its card.
4. Within ~5 s browser B shows a "Roadblock!" card and the store's line tag turns red.
5. Browser B: **Find a way around** → Stage 2 moves to The Cheesecake Factory, 4 min to spare. Clear it, walk to the exit and press **Finish 🏁** for the score screen (2 stars, because 4 min is under the 5 min needed for 3).

The game part is only in the page: 3 stars = out with 5+ min to spare, 2 = out on time, 1 = late. XP and the avatar are saved in the browser's localStorage, so there are no accounts and the backend doesn't know about them. Routes and times still come from the solver.

## API

| Method | Path | What |
|---|---|---|
| GET | `/api/map` | Floor graph, stores, hours (cached by the client) |
| POST | `/api/plan` | Plan or replan; stateless (current node, time and finished groups are in the request) |
| POST | `/api/reports` | Queue report → 202; retries with the same `clientReqId` return the same report; 429 over 10/min |
| GET | `/api/mall/status` | Latest line per store, read from Redis only |
| POST | `/api/parse` | One sentence → structured trip request via Claude tool use (503 without an API key, 5/day per IP) |
| POST | `/api/demo/queue` | Demo console; same pipeline, labelled "demo"; 429 over 30/min site-wide |
| GET | `/api/route?stops=A,B,C` | Debug: shortest walk through fixed stops |

## Map data

I drew the map myself as a simple schematic (north is on the left so it fits a wide screen). It is not a copy of the mall's official map, but on 2026-12-25 I checked it against the mall's [interactive map](https://bellevuecollection.com/interactive-map/) and store pages: which floor each store is on, roughly where it sits, where the escalators and elevators are, and the regular Saturday hours.

Two things I have not measured yet. Walking times are estimated from distances on the map at about 1.3 m/s. And for each pair of escalators I don't know which side goes up, so a pair is two one-way edges between the same two points. Both need a walk through the mall to confirm.

| File | Columns | Notes |
|---|---|---|
| `nodes.csv` | id, floor, x, y, type | type: STORE / ESCALATOR / ELEVATOR / ENTRANCE / CORRIDOR / LANDMARK (a label only, e.g. Macy's) |
| `edges.csv` | from, to, walk_seconds, bidirectional | escalators are one-way (`false`) |
| `stores.csv` | id, name, category, floor, node_id, open_time, close_time, default_dwell_min | regular Saturday hours |

Node ids start with the floor (`F1-CC`, `F2-ESC-N`) so a route is easy to read in logs. There are 9 stores for now.

`data/test-mall` is the first map I made up before checking the real one. The 26 solver tests were calculated by hand against it, so I kept it for the tests instead of redoing the math.

## Load test results

Measured 2026-12-24 with k6 on one 4-core (2.1 GHz Xeon), 15 GB cloud container that also ran the API, worker, MySQL and Redis. Highest load tried, not the limit.

| Metric | Load | Result |
|---|---|---|
| `GET /api/mall/status` P95 | 2,000 users, one refresh every 2 s | 51 ms, 0 errors |
| `POST /api/reports` P95 | 1,000 reports/s to one store | 106 ms, 0 errors |
| Report stored → Redis updated, P95 | 100 / 1,000 reports/s | 199 / 116 ms |
| Report → visible to another user, P95 | 5 s polling (calculated), 40 probes | 4.8 s |
| Backlog of 450 events, worker restart to empty | 500 requests incl. 50 retries, 3 runs | 4.7-5.1 s, mostly JVM start; 450 DONE, 0 NEW, 0 FAILED |

Scripts and how to run them: [loadtest/](loadtest/README.md).

## Roadmap

- [x] Multi-module skeleton, Docker Compose, Flyway schema, CSV import
- [x] Dijkstra on a directed graph with predecessor paths, `/api/map`, SVG floor map
- [x] Map redrawn after checking the mall's interactive map: 3 floors, 9 stores, real escalator and elevator spots
- [x] Route solver: store choice × visit order, opening hours, walk to exit, LATE vs INFEASIBLE_HOURS (26 hand-calculated tests)
- [x] `/api/plan`, trip form, itinerary panel, three preset trips
- [x] Queue reports: idempotent writes, transactional outbox, `SKIP LOCKED` worker, Lua compare-and-set into Redis, 5 s polling, live replanning, demo console
- [x] Standalone worker process
- [ ] On-site check of walking times and which escalator goes up
- [x] Claude tool use: free text → structured trip request, follow-up questions, server-side validation with one retry
- [ ] Run the parser eval with a real key and record the pass rate
- [x] Reliability tests: same timestamp, out-of-order write-back, backlog catch-up (500 requests incl. 50 retries), crash point, cross-date clock, Redis expiry
- [x] k6 load tests with real numbers (found and fixed one Redis connection opened per status read)
- [x] Deployment setup: Docker images, environment-based config, CORS, real client IP behind a proxy ([guide, Chinese](docs/deploy-guide.md))
- [x] One-server setup with HTTPS, images built by GitHub Actions ([guide, Chinese](docs/deploy-gcp.md))
- [x] Online on Google Cloud since 2026-12-25
