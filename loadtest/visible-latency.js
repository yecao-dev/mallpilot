// Metrics 2 and 3, seen from the outside.
//   summary_latency: A's POST returns -> a client polling every 50 ms sees the new value
//                    (report in MySQL -> worker -> Redis -> status API).
//   visible_latency: A's POST returns -> browser B, polling every 5 s like the real page, sees it.
//                    This adds 0-5 s of polling wait, so it is the number a user actually feels.
// Background readers keep /api/mall/status busy at the same time (READERS VUs, every 2 s).
// The probe store S07 (Sephora) is not touched by anything else, and each probe changes its value.
// Run: k6 run -e PROBES=30 -e READERS=200 loadtest/visible-latency.js
import http from 'k6/http';
import { check, sleep } from 'k6';
import { Trend, Counter } from 'k6/metrics';
import { BASE, JSON_HEADERS, getStatus, waitOf, uuid } from './lib.js';

const PROBES = Number(__ENV.PROBES || 30);
const READERS = Number(__ENV.READERS || 200);
const PROBE_STORE = 'S07';
const WAITS = [0, 10, 20, 30];

const summaryLatency = new Trend('summary_latency', true);
const visibleLatency = new Trend('visible_latency', true);
const notSeen = new Counter('probe_not_seen');

export const options = {
  scenarios: {
    probe: { executor: 'per-vu-iterations', vus: 1, iterations: PROBES, maxDuration: '20m', exec: 'probe' },
    readers: { executor: 'constant-vus', vus: READERS, duration: `${PROBES * 9 + 10}s`, exec: 'reader' },
  },
  summaryTrendStats: ['avg', 'p(50)', 'p(95)', 'p(99)', 'max'],
};

export function reader() {
  getStatus({ name: 'status_background' });
  sleep(2);
}

export function probe() {
  const before = waitOf(getStatus({ name: 'probe_poll' }), PROBE_STORE);
  const choices = WAITS.filter((w) => w !== before);
  const target = choices[Math.floor(Math.random() * choices.length)];

  // B's 5 s polling timer is already running when A reports: its next poll is 0-5 s away.
  const bPhase = Math.random() * 5;

  const res = http.post(`${BASE}/api/reports`,
    JSON.stringify({ storeId: PROBE_STORE, waitMin: target, reporterId: uuid(), clientReqId: uuid() }),
    { ...JSON_HEADERS, tags: { name: 'probe_report' } });
  check(res, { 'probe accepted': (r) => r.status === 202 });
  const t0 = Date.now();

  // Fast poller: when does the new value first appear at all?
  let seenAt = null;
  while (Date.now() - t0 < 10000) {
    if (waitOf(getStatus({ name: 'probe_poll' }), PROBE_STORE) === target) { seenAt = Date.now(); break; }
    sleep(0.05);
  }
  if (seenAt === null) { notSeen.add(1); sleep(3); return; }
  summaryLatency.add(seenAt - t0);

  // Browser B polls at t0 + bPhase, + 5, + 10 ...: it sees the value at its first poll after seenAt.
  let bPoll = t0 + bPhase * 1000;
  while (bPoll < seenAt) bPoll += 5000;
  visibleLatency.add(bPoll - t0);

  sleep(3); // gap between probes
}
