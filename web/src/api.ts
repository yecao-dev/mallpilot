import type { MallMap, RouteResponse } from './types'

async function getJson<T>(url: string): Promise<T> {
  const res = await fetch(url)
  if (!res.ok) throw new Error(`${res.status} ${await res.text()}`)
  return res.json() as Promise<T>
}

export const fetchMap = () => getJson<MallMap>('/api/map')

export const fetchRoute = (stops: string[]) =>
  getJson<RouteResponse>(`/api/route?stops=${encodeURIComponent(stops.join(','))}`)
