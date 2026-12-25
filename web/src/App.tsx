import { useCallback, useEffect, useState } from 'react'
import { fetchMap, fetchStatus, postPlan } from './api'
import { FloorMap, MapLegend, type RouteStop } from './FloorMap'
import { LinesPanel } from './LinesPanel'
import { PRESETS } from './presets'
import { SentenceInput } from './SentenceInput'
import { TripFormPanel, toRequest, type Progress, type TripForm } from './TripFormPanel'
import { TripPanel, type DoneStop } from './TripPanel'
import type { MallMap, PlanResponse, PlanStop, StoreStatus } from './types'

const POLL_MS = 5000 // no WebSocket in the MVP: polling every 5 s is simple and good enough for the demo

export default function App() {
  const [map, setMap] = useState<MallMap | null>(null)
  const [form, setForm] = useState<TripForm>(PRESETS[0].form)
  const [plan, setPlan] = useState<PlanResponse | null>(null)
  const [done, setDone] = useState<DoneStop[]>([])
  const [progress, setProgress] = useState<Progress | null>(null)
  const [lines, setLines] = useState<Map<string, StoreStatus>>(new Map())
  const [busy, setBusy] = useState(false)
  const [tab, setTab] = useState<'form' | 'sentence'>('form')
  const [error, setError] = useState<string | null>(null)

  useEffect(() => { fetchMap().then(setMap).catch((e) => setError(String(e))) }, [])

  const refreshLines = useCallback(() => {
    if (!map) return
    const nodeOf = new Map(map.stores.map((s) => [s.id, s.nodeId]))
    fetchStatus()
      .then((st) => setLines(new Map(st.stores.map((s) => [nodeOf.get(s.storeId) ?? s.storeId, s]))))
      .catch(() => { /* keep the last known lines; the next poll will try again */ })
  }, [map])

  useEffect(() => {
    refreshLines()
    const t = setInterval(refreshLines, POLL_MS)
    return () => clearInterval(t)
  }, [refreshLines])

  const run = async (f: TripForm, p?: Progress) => {
    setBusy(true)
    setError(null)
    try {
      setPlan(await postPlan(toRequest(f, p)))
    } catch (e) {
      setError(e instanceof Error ? e.message : String(e))
    } finally {
      setBusy(false)
    }
  }

  const startNew = (f: TripForm) => {
    setForm(f)
    setDone([])
    setProgress(null)
    run(f)
  }

  const markDone = (s: PlanStop) => {
    setDone([...done, { group: s.group, storeName: s.storeName, leave: s.leave }])
    // You are now standing at this store, at the time you leave it (editable before replanning).
    setProgress({ atNode: s.storeId, clock: s.leave, completed: [...(progress?.completed ?? []), s.group] })
    setPlan(plan && { ...plan, stops: plan.stops.filter((x) => x.group !== s.group) })
  }

  if (!map) return <p className={error ? 'error' : ''}>{error ? `Cannot reach the API: ${error}` : 'Loading…'}</p>

  // One node sequence for the remaining trip: each stop's path, then the walk to the exit.
  const path = plan && plan.status !== 'INFEASIBLE_HOURS'
    ? [...plan.stops.flatMap((s, i) => (i === 0 ? s.path : s.path.slice(1))),
       ...(plan.stops.length ? plan.exitPath.slice(1) : plan.exitPath)]
    : []
  const stops: RouteStop[] = plan ? plan.stops.map((s, i) => ({ nodeId: s.storeId, label: String(i + 1) })) : []

  const floors = [...new Set(map.nodes.map((n) => n.floor))].sort((a, b) => b - a) // top floor first, like a directory

  return (
    <div className="page">
      <header>
        <h1>MallPilot</h1>
        <span>{map.mall} · opening hours as of {map.hoursDate} · lines refresh every 5 s</span>
      </header>
      <main>
        <section className="maps">
          {floors.map((f) => <FloorMap key={f} map={map} floor={f} path={path} stops={stops} lines={lines} />)}
          <MapLegend />
          <LinesPanel map={map} lines={lines} onReported={() => setTimeout(refreshLines, 800)} />
        </section>
        <aside>
          <div className="presets">
            {PRESETS.map((p) => <button key={p.name} title={p.note} onClick={() => startNew(p.form)}>{p.name}</button>)}
          </div>
          <details open={!plan}>
            <summary>Plan a trip</summary>
            <div className="tabs">
              <button className={tab === 'form' ? 'on' : ''} onClick={() => setTab('form')}>Form</button>
              <button className={tab === 'sentence' ? 'on' : ''} onClick={() => setTab('sentence')}>One sentence</button>
            </div>
            {tab === 'form'
              ? <TripFormPanel map={map} form={form} onChange={setForm} onSubmit={() => startNew(form)} busy={busy} />
              : <SentenceInput form={form} onParsed={(f) => { setTab('form'); startNew(f) }} />}
          </details>
          {error && <p className="error">{error}</p>}
          {plan && (
            <TripPanel plan={plan} done={done} clock={progress?.clock ?? null} lines={lines} busy={busy}
              onDone={markDone}
              onClockChange={(t) => progress && setProgress({ ...progress, clock: t })}
              onReplan={() => progress && run(form, progress)} />
          )}
        </aside>
      </main>
    </div>
  )
}
