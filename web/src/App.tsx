import { useEffect, useState } from 'react'
import { fetchMap, postPlan } from './api'
import { FloorMap, type RouteStop } from './FloorMap'
import { PRESETS } from './presets'
import { TripFormPanel, toRequest, type TripForm } from './TripFormPanel'
import { TripPanel } from './TripPanel'
import type { MallMap, PlanResponse } from './types'

export default function App() {
  const [map, setMap] = useState<MallMap | null>(null)
  const [form, setForm] = useState<TripForm>(PRESETS[0].form)
  const [plan, setPlan] = useState<PlanResponse | null>(null)
  const [busy, setBusy] = useState(false)
  const [error, setError] = useState<string | null>(null)

  useEffect(() => { fetchMap().then(setMap).catch((e) => setError(String(e))) }, [])

  const run = async (f: TripForm) => {
    setBusy(true)
    setError(null)
    try {
      setPlan(await postPlan(toRequest(f)))
    } catch (e) {
      setError(e instanceof Error ? e.message : String(e))
    } finally {
      setBusy(false)
    }
  }

  if (!map) return <p className={error ? 'error' : ''}>{error ? `Cannot reach the API: ${error}` : 'Loading…'}</p>

  // One node sequence for the whole trip: each stop's path, then the walk to the exit.
  const path = plan
    ? [...plan.stops.flatMap((s, i) => (i === 0 ? s.path : s.path.slice(1))),
       ...(plan.stops.length ? plan.exitPath.slice(1) : plan.exitPath)]
    : []
  const stops: RouteStop[] = plan ? plan.stops.map((s, i) => ({ nodeId: s.storeId, label: String(i + 1) })) : []

  return (
    <div className="page">
      <header>
        <h1>MallPilot</h1>
        <span>{map.mall} · opening hours as of {map.hoursDate}</span>
      </header>
      <main>
        <section className="maps">
          <FloorMap map={map} floor={2} path={path} stops={stops} />
          <FloorMap map={map} floor={1} path={path} stops={stops} />
        </section>
        <aside>
          <div className="presets">
            {PRESETS.map((p) => (
              <button key={p.name} title={p.note} onClick={() => { setForm(p.form); run(p.form) }}>{p.name}</button>
            ))}
          </div>
          <TripFormPanel map={map} form={form} onChange={setForm} onSubmit={() => run(form)} busy={busy} />
          {error && <p className="error">{error}</p>}
          {plan && <TripPanel plan={plan} />}
        </aside>
      </main>
    </div>
  )
}
