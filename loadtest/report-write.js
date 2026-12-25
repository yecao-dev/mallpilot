// Metric 4: write throughput. RATE reports per second all go to one hot store (S02, Cheesecake Factory).
// Each request uses a fresh reporterId so the per-reporter limit (10/min) never kicks in; this measures
// the write path (report + outbox insert in one transaction), not the rate limiter.
// Run: k6 run -e RATE=200 loadtest/report-write.js
import { check } from 'k6';
import { postReport, uuid } from './lib.js';

const RATE = Number(__ENV.RATE || 100);
const WAITS = [0, 10, 20, 30];

export const options = {
  scenarios: {
    hot_store: {
      executor: 'constant-arrival-rate',
      rate: RATE,
      timeUnit: '1s',
      duration: __ENV.DURATION || '60s',
      preAllocatedVUs: Math.max(20, RATE),
      maxVUs: RATE * 4,
    },
  },
  thresholds: {
    http_req_failed: ['rate<0.01'],
    http_req_duration: ['p(95)<300'],
    dropped_iterations: ['count<1'],
  },
  summaryTrendStats: ['avg', 'p(50)', 'p(95)', 'p(99)', 'max'],
};

export default function () {
  const res = postReport('S02', WAITS[Math.floor(Math.random() * 4)], uuid(), uuid());
  check(res, { 'accepted 202': (r) => r.status === 202 });
}
