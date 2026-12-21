import { useEffect, useState } from 'react'
import { fetchMap, fetchRoute } from './api'
import { FloorMap, type RouteStop } from './FloorMap'
import type { MallMap, RouteResponse } from './types'

// Day 2: a fixed visiting order, just to prove the map + shortest paths work end to end.
// From Day 5 on the planner chooses stores and order itself.
const DEMO_STOPS = ['F1-ENTRANCE-A', 'S01', 'S05', 'S02', 'F1-ENTRANCE-A']

export default function App() {
  const [map, setMap] = useState<MallMap | null>(null)
  const [route, setRoute] = useState<RouteResponse | null>(null)
  const [error, setError] = useState<string | null>(null)

  useEffect(() => {
    Promise.all([fetchMap(), fetchRoute(DEMO_STOPS)])
      .then(([m, r]) => { setMap(m); setRoute(r) })
      .catch((e) => setError(String(e)))
  }, [])

  if (error) return <p className="error">Cannot reach the API: {error}</p>
  if (!map || !route) return <p>Loading…</p>

  // Join legs into one node sequence, dropping the repeated node where two legs meet.
  const path = route.legs.flatMap((leg, i) => (i === 0 ? leg.path : leg.path.slice(1)))
  const stops: RouteStop[] = DEMO_STOPS.slice(1, -1).map((id, i) => ({ nodeId: id, label: String(i + 1) }))
  const name = (id: string) =>
    map.stores.find((s) => s.nodeId === id)?.name ?? id.replace(/^F(\d)-ENTRANCE-(\w)$/, 'Entrance $2 (L$1)')

  return (
    <div className="page">
      <header>
        <h1>MallPilot</h1>
        <span>{map.mall} · hours as of {map.hoursDate}</span>
      </header>
      <main>
        <section className="maps">
          <FloorMap map={map} floor={2} path={path} stops={stops} />
          <FloorMap map={map} floor={1} path={path} stops={stops} />
        </section>
        <aside>
          <h2>Fixed route (Day 2 demo)</h2>
          <ol className="legs">
            {route.legs.map((leg) => (
              <li key={leg.from + leg.to}>
                {name(leg.from)} → {name(leg.to)}
                <span className="muted"> {Math.round(leg.seconds / 6) / 10} min walk</span>
              </li>
            ))}
          </ol>
          <p><strong>Total walking:</strong> {Math.round(route.totalSeconds / 6) / 10} min</p>
        </aside>
      </main>
    </div>
  )
}
