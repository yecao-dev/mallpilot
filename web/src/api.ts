import type { MallMap, PlanRequest, PlanResponse } from './types'

async function readJson<T>(res: Response): Promise<T> {
  if (!res.ok) {
    let msg = `${res.status}`
    try { msg = (await res.json()).detail ?? msg } catch { /* not JSON */ }
    throw new Error(msg)
  }
  return res.json() as Promise<T>
}

export const fetchMap = () => fetch('/api/map').then((r) => readJson<MallMap>(r))

export const postPlan = (body: PlanRequest) =>
  fetch('/api/plan', {
    method: 'POST',
    headers: { 'Content-Type': 'application/json' },
    body: JSON.stringify(body),
  }).then((r) => readJson<PlanResponse>(r))
