// Shared helpers for the k6 scripts. BASE_URL defaults to the local API.
import http from 'k6/http';

export const BASE = __ENV.BASE_URL || 'http://localhost:8080';
export const JSON_HEADERS = { headers: { 'Content-Type': 'application/json' } };

export function uuid() {
  // good enough for clientReqId / reporterId in a test (not crypto)
  return 'xxxxxxxx-xxxx-4xxx-yxxx-xxxxxxxxxxxx'.replace(/[xy]/g, (c) => {
    const r = (Math.random() * 16) | 0;
    return (c === 'x' ? r : (r & 0x3) | 0x8).toString(16);
  });
}

export function postReport(storeId, waitMin, reporterId, clientReqId, tags = {}) {
  return http.post(`${BASE}/api/reports`,
    JSON.stringify({ storeId, waitMin, reporterId, clientReqId }),
    { ...JSON_HEADERS, tags });
}

export function getStatus(tags = {}) {
  return http.get(`${BASE}/api/mall/status`, { tags });
}

export function waitOf(statusRes, storeId) {
  const s = statusRes.json('stores').find((x) => x.storeId === storeId);
  return s ? s.waitMin : null;
}
