// Metric 1: GET /api/mall/status P95 while VUS users each refresh every 2 s (like the web page polling).
// Run: k6 run -e VUS=500 loadtest/status-read.js
import { check, sleep } from 'k6';
import { getStatus } from './lib.js';

const VUS = Number(__ENV.VUS || 200);

export const options = {
  scenarios: {
    readers: { executor: 'constant-vus', vus: VUS, duration: __ENV.DURATION || '60s' },
  },
  thresholds: {
    http_req_failed: ['rate<0.01'],
    http_req_duration: ['p(95)<200'],
  },
  summaryTrendStats: ['avg', 'p(50)', 'p(95)', 'p(99)', 'max'],
};

export default function () {
  const res = getStatus();
  check(res, { 'status 200': (r) => r.status === 200 });
  sleep(2);
}
