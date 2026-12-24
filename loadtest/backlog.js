// Metrics 5 and 6: 500 requests while the worker is stopped, 50 of them retries of an earlier request
// (same reporterId + clientReqId). Spread over 100 reporters so nobody hits the 10/min limit.
// loadtest/backlog.sh runs this and then checks the catch-up.
import { check } from 'k6';
import exec from 'k6/execution';
import { postReport } from './lib.js';

const RUN = __ENV.RUN_ID || String(Date.now());
const STORES = ['S01', 'S02', 'S03', 'S04', 'S05', 'S06', 'S07', 'S08'];
const WAITS = [0, 10, 20, 30];

export const options = {
  scenarios: {
    originals: { executor: 'shared-iterations', vus: 20, iterations: 450, exec: 'original' },
    retries: { executor: 'shared-iterations', vus: 5, iterations: 50, exec: 'retry', startTime: '10s' },
  },
  thresholds: { checks: ['rate==1'] },
};

function send(i) {
  return postReport(STORES[i % 8], WAITS[Math.floor(i / 8) % 4], `r${i % 100}-${RUN}`, `q${i}-${RUN}`);
}

export function original() {
  const res = send(exec.scenario.iterationInTest);
  check(res, { 'accepted': (r) => r.status === 202 && r.json('duplicate') === false });
}

export function retry() {
  const res = send(exec.scenario.iterationInTest * 9);
  check(res, { 'recognised as duplicate': (r) => r.status === 202 && r.json('duplicate') === true });
}
