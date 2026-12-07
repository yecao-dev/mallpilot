-- MallPilot schema v1. Flyway runs this once; never edit it after it is applied, add V2__... instead.

-- ---------- Static map data (re-imported from data/<mall>/*.csv on startup) ----------
CREATE TABLE map_node (
  id     VARCHAR(32) PRIMARY KEY,
  floor  TINYINT     NOT NULL,
  x      INT         NOT NULL,
  y      INT         NOT NULL,
  type   VARCHAR(16) NOT NULL                 -- STORE / ESCALATOR / ELEVATOR / ENTRANCE / CORRIDOR
);

CREATE TABLE map_edge (
  from_node     VARCHAR(32) NOT NULL,
  to_node       VARCHAR(32) NOT NULL,
  walk_seconds  INT         NOT NULL,
  bidirectional BOOLEAN     NOT NULL,         -- escalators are false: one direction only
  PRIMARY KEY (from_node, to_node)
);

CREATE TABLE store (
  id                VARCHAR(16) PRIMARY KEY,
  name              VARCHAR(64) NOT NULL,
  category          VARCHAR(32) NOT NULL,
  floor             TINYINT     NOT NULL,
  node_id           VARCHAR(32) NOT NULL,
  open_time         TIME        NOT NULL,     -- hours on the demo date (2026-12-12)
  close_time        TIME        NOT NULL,
  default_dwell_min INT         NOT NULL
);

-- ---------- Crowdsourced queue reports (the data the database must not lose) ----------
CREATE TABLE queue_report (
  id            BIGINT AUTO_INCREMENT PRIMARY KEY,
  store_id      VARCHAR(16) NOT NULL,
  reporter_id   CHAR(36)    NOT NULL,         -- anonymous browser UUID, kept in localStorage
  client_req_id CHAR(36)    NOT NULL,         -- one per report; reused when the client retries
  wait_min      SMALLINT    NOT NULL,         -- 0 / 10 / 20 / 30
  is_demo       BOOLEAN     NOT NULL DEFAULT FALSE,
  reported_at   DATETIME(3) NOT NULL,         -- server time, never the client's clock
  UNIQUE KEY uk_reporter_req (reporter_id, client_req_id),   -- idempotent retries
  KEY idx_store_latest (store_id, reported_at, id)           -- "latest report for a store"
);

-- Written in the SAME transaction as queue_report (transactional outbox); the worker polls it.
CREATE TABLE outbox_event (
  id           BIGINT AUTO_INCREMENT PRIMARY KEY,
  store_id     VARCHAR(16) NOT NULL,
  report_id    BIGINT      NOT NULL,
  status       VARCHAR(8)  NOT NULL DEFAULT 'NEW',   -- NEW / DONE / FAILED
  attempts     INT         NOT NULL DEFAULT 0,
  created_at   DATETIME(3) NOT NULL,
  processed_at DATETIME(3) NULL,
  KEY idx_status_id (status, id)                     -- worker: WHERE status='NEW' ORDER BY id
);
