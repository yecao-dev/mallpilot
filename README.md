# MallPilot

**A time-boxed trip planner for one shopping mall (Bellevue Square, WA).**

Tell it "I have 70 minutes: try headphones, then eat, and be out by 3:10." MallPilot picks which store to visit for each need, orders the stops, and draws the walking route on a two-floor map. Mid-trip, if someone reports a 30-minute line at your restaurant, it replans from where you are standing, swaps in another restaurant, and tells you how many minutes you'll have left when you reach the exit.

Why not just ask a chatbot? A general model doesn't know which corridors connect, which way the escalators run, when each store closes, or where the lines are right now. MallPilot computes routes and times with deterministic code; the LLM only turns a sentence into a structured request.

> Status: **in progress** (started 2026-12-07). Week 1 builds the map and route solver, week 2 adds live queue reports and replanning, week 3 adds the Claude parser, a separate worker, and load tests.

## Architecture

```
mallpilot/
├── mallpilot-core      Plain Java: floor graph, CSV loading, route solver (no Spring, fast tests)
├── mallpilot-common    Shared by api + worker: MyBatis-Plus entities/mappers, Redis Lua scripts
├── mallpilot-api       Spring Boot: REST API, report transaction, Claude parsing, rate limiting
├── mallpilot-worker    Spring Boot: polls the transactional outbox, updates Redis summaries
├── data/bellevue/      nodes.csv, edges.csv, stores.csv (hand-drawn floor graph)
└── docker-compose.yml  MySQL 8.4 + Redis 7.4
```

**Planned data flow for queue reports:** `POST /api/reports` writes `queue_report` + `outbox_event` in one transaction → worker claims events with `FOR UPDATE SKIP LOCKED` → recomputes the latest report per store from MySQL → writes it to Redis with a Lua compare-and-set → `GET /api/mall/status` reads Redis.

## Tech stack

Java 21 · Spring Boot 3.5 · MySQL 8.4 · Flyway · MyBatis-Plus · Redis 7 · Claude API (tool use) · React + SVG (planned) · JUnit 5 / Testcontainers / k6 (planned)

## Run locally

Prerequisites: JDK 21 and Docker Desktop.

```bash
docker compose up -d                     # MySQL + Redis
./mvnw install -DskipTests               # build all modules
./mvnw -pl mallpilot-api spring-boot:run # Flyway creates tables, CSV map data is imported
curl localhost:8080/actuator/health      # db + redis should be UP
```

Run the tests: `./mvnw test`

## Map data

The floor graph is drawn by hand from walking the mall, not copied from the official map.

| File | Columns | Notes |
|---|---|---|
| `nodes.csv` | id, floor, x, y, type | type: STORE / ESCALATOR / ELEVATOR / ENTRANCE / CORRIDOR |
| `edges.csv` | from, to, walk_seconds, bidirectional | escalators are one-way (`false`) |
| `stores.csv` | id, name, category, floor, node_id, open_time, close_time, default_dwell_min | hours for the demo date |

Node ids carry the floor (`F1-C03`, `F2-ESC-S-DOWN`) so a route is readable in logs. Store list, walking times and hours are **approximate until the on-site check on 2026-12-12**; all hours are for that date.

## Roadmap

- [x] Day 1: multi-module skeleton, Docker Compose, Flyway schema, CSV import
- [ ] Dijkstra on a directed graph with predecessor paths, `/api/map`, SVG floor map
- [ ] Route solver: store choice × visit order, opening hours, walk to exit, LATE vs INFEASIBLE_HOURS
- [ ] Queue reports: idempotent writes, transactional outbox, Redis summaries, live replanning
- [ ] Claude tool use: free text → structured trip request, follow-up questions
- [ ] Standalone worker, crash tests, load tests with real numbers
