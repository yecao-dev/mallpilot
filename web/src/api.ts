import type { MallMap, MallStatus, ParseResponse, PlanRequest, PlanResponse, ReportResponse } from './types'

/**
 * Empty in dev (Vite proxies /api). Online the page and the api are on different domains, so Vercel sets
 * VITE_API_BASE_URL at build time, e.g. https://mallpilot-api.up.railway.app
 */
const API_BASE = (import.meta.env.VITE_API_BASE_URL ?? '').replace(/\/+$/, '')

async function readJson<T>(res: Response): Promise<T> {
  if (!res.ok) {
    let msg = res.status === 429 ? 'Too many requests, try again later.' : `${res.status}`
    try { msg = (await res.json()).detail ?? msg } catch { /* not JSON */ }
    throw new Error(msg)
  }
  return res.json() as Promise<T>
}

const postJson = (url: string, body: unknown) =>
  fetch(API_BASE + url, { method: 'POST', headers: { 'Content-Type': 'application/json' }, body: JSON.stringify(body) })

export const fetchMap = () => fetch(API_BASE + '/api/map').then((r) => readJson<MallMap>(r))
export const fetchStatus = () => fetch(API_BASE + '/api/mall/status').then((r) => readJson<MallStatus>(r))
export const postPlan = (body: PlanRequest) => postJson('/api/plan', body).then((r) => readJson<PlanResponse>(r))
export const postParse = (text: string, now: string, currentNode: string) =>
  postJson('/api/parse', { text, now, currentNode }).then((r) => readJson<ParseResponse>(r))

export const postDemoQueue = (storeId: string, waitMin: number) =>
  postJson('/api/demo/queue', { storeId, waitMin }).then((r) => readJson<ReportResponse>(r))

/**
 * Anonymous reporter id: created once per browser and kept in localStorage, so the server can rate-limit
 * and de-duplicate without accounts.
 */
export function reporterId(): string {
  const KEY = 'mallpilot.reporterId'
  let id = localStorage.getItem(KEY)
  if (!id) {
    id = crypto.randomUUID()
    localStorage.setItem(KEY, id)
  }
  return id
}

/**
 * One report = one clientReqId. If the network drops we retry with the SAME id, so the server stores it
 * once even if the first attempt actually got through.
 */
export async function postReport(storeId: string, waitMin: number): Promise<ReportResponse> {
  const body = { storeId, waitMin, reporterId: reporterId(), clientReqId: crypto.randomUUID() }
  for (let attempt = 1; ; attempt++) {
    try {
      return await readJson<ReportResponse>(await postJson('/api/reports', body))
    } catch (e) {
      const networkError = e instanceof TypeError // fetch throws TypeError when there is no response at all
      if (!networkError || attempt >= 3) throw e
      await new Promise((r) => setTimeout(r, 500 * attempt))
    }
  }
}
