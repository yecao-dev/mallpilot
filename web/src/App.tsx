import { useCallback, useEffect, useMemo, useState } from 'react'
import { fetchMap, fetchStatus, postPlan } from './api'
import { DemoTools } from './DemoTools'
import { FloorMap, MapLegend, type RouteStop } from './FloorMap'
import { entranceName } from './names'
import { PRESETS } from './presets'
import { QuickStart } from './QuickStart'
import { SentenceInput } from './SentenceInput'
import { buildSteps } from './steps'
import { StoreCard } from './StoreCard'
import { TripFormPanel, toRequest, type Progress, type TripForm } from './TripFormPanel'
import { TripPanel, type DoneStop } from './TripPanel'
import type { MallMap, PlanResponse, PlanStop, StoreInfo, StoreStatus } from './types'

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
  const [floor, setFloor] = useState(1)
  const [allFloors, setAllFloors] = useState(false)
  const [selected, setSelected] = useState<string | null>(null) // node id of the store whose card is open
  const [step, setStep] = useState(0)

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

  const steps = useMemo(() => (map && plan ? buildSteps(map, plan) : []), [map, plan])

  /** Move the walk-through, and turn the map to the floor that step is on. */
  const goToStep = (i: number, list = steps) => {
    if (!list[i]) return
    setStep(i)
    setFloor(list[i].floor)
    setSelected(null)
  }

  const run = async (f: TripForm, p?: Progress) => {
    if (!map) return
    setBusy(true)
    setError(null)
    try {
      const next = await postPlan(toRequest(f, p))
      setPlan(next)
      goToStep(0, buildSteps(map, next))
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

  const clearTrip = () => {
    setPlan(null)
    setDone([])
    setProgress(null)
    setStep(0)
  }

  const markDone = (s: PlanStop) => {
    if (!map || !plan) return
    setDone([...done, { group: s.group, storeName: s.storeName, leave: s.leave }])
    // You are now standing at this store, at the time you leave it (editable before replanning).
    setProgress({ atNode: s.storeId, clock: s.leave, completed: [...(progress?.completed ?? []), s.group] })
    const rest = { ...plan, stops: plan.stops.filter((x) => x.group !== s.group) }
    setPlan(rest)
    goToStep(0, buildSteps(map, rest))
  }

  if (!map) return <p className={error ? 'error' : 'loading'}>{error ? `Cannot reach the API: ${error}` : 'Loading the map…'}</p>

  /** From a store's card: make this the store for its category, or take the category out again. */
  const toggleStore = (store: StoreInfo) => {
    const need = form.needs.find((n) => n.group === store.category)
    const only = need?.candidates.length === 1 && need.candidates[0] === store.id
    const needs = only
      ? form.needs.filter((n) => n.group !== store.category)
      : need
        ? form.needs.map((n) => (n.group === store.category ? { ...n, candidates: [store.id] } : n))
        : [...form.needs, { group: store.category, candidates: [store.id], dwellMin: null }]
    const next = { ...form, needs }
    setSelected(null)
    if (!plan) setForm(next)
    else if (needs.length === 0) { setForm(next); clearTrip() }
    else startNew(next)
  }

  // One node sequence for the remaining trip: each stop's path, then the walk to the exit.
  const path = plan && plan.status !== 'INFEASIBLE_HOURS'
    ? [...plan.stops.flatMap((s, i) => (i === 0 ? s.path : s.path.slice(1))),
       ...(plan.stops.length ? plan.exitPath.slice(1) : plan.exitPath)]
    : []
  const stops: RouteStop[] = plan ? plan.stops.map((s, i) => ({ nodeId: s.storeId, label: String(i + 1) })) : []
  const byId = new Map(map.nodes.map((n) => [n.id, n]))
  const storeById = new Map(map.stores.map((s) => [s.id, s]))
  const storeAtNode = new Map(map.stores.map((s) => [s.nodeId, s]))

  const floors = [...new Set(map.nodes.map((n) => n.floor))].sort((a, b) => b - a) // top floor first, like a directory
  const stopsOn = (f: number) => stops.filter((s) => byId.get(s.nodeId)?.floor === f).length
  // While a trip is being put together, ring every store that could be picked for it.
  const picked = plan ? undefined
    : new Set(form.needs.flatMap((n) => n.candidates).map((id) => storeById.get(id)?.nodeId ?? id))
  const pickedOn = (f: number) => [...(picked ?? [])].filter((id) => byId.get(id)?.floor === f).length
  const current = steps[step]
  const openStore = selected ? storeAtNode.get(selected) : undefined
  const need = openStore && form.needs.find((n) => n.group === openStore.category)

  const card = openStore && (
    <StoreCard key={openStore.id} store={openStore} line={lines.get(openStore.nodeId)}
      inTrip={need?.candidates.length === 1 && need.candidates[0] === openStore.id}
      onToggleTrip={() => toggleStore(openStore)}
      onReported={() => setTimeout(refreshLines, 800)}
      onClose={() => setSelected(null)} />
  )

  const startName = progress ? (storeById.get(progress.atNode)?.name ?? 'where you are') : `the ${entranceName(form.startNode).toLowerCase()}`

  return (
    <div className="page">
      <header>
        <svg className="logo" viewBox="0 0 32 32" aria-hidden="true">
          <rect width="32" height="32" rx="9" />
          <path d="M8 23 L8 11 L16 19 L24 9" />
          <circle cx="24" cy="9" r="3" />
        </svg>
        <h1>MallPilot</h1>
        <span className="where">{map.mall}</span>
        {plan && <button className="new-trip" onClick={clearTrip}>New trip</button>}
      </header>

      <main className={plan ? 'has-plan' : ''}>
        <section className="map-card">
          <div className="map-bar">
            <div className="floor-tabs" role="tablist" aria-label="Floor">
              {floors.map((f) => (
                <button key={f} role="tab" aria-selected={!allFloors && f === floor}
                  className={!allFloors && f === floor ? 'floor-tab on' : 'floor-tab'}
                  onClick={() => { setAllFloors(false); setFloor(f); setSelected(null) }}>
                  Level {f}
                  {stopsOn(f) > 0 && <span className="tab-badge" title="Stops on this floor">{stopsOn(f)}</span>}
                  {pickedOn(f) > 0 && <span className="tab-badge hint" title="Stores you could visit on this floor">{pickedOn(f)}</span>}
                </button>
              ))}
              <button role="tab" aria-selected={allFloors} className={allFloors ? 'floor-tab on' : 'floor-tab'}
                onClick={() => { setAllFloors(true); setSelected(null) }}>All</button>
            </div>
            <MapLegend />
          </div>

          <div className="maps">
            {(allFloors ? floors : [floor]).map((f) => (
              <FloorMap key={f} map={map} floor={f} path={path} stops={stops} lines={lines}
                activeNodes={current?.nodes} picked={picked}
                selected={selected ?? undefined} card={card}
                onStoreClick={(s) => setSelected(selected === s.nodeId ? null : s.nodeId)}
                onLiftClick={allFloors ? undefined : (to) => { setFloor(to); setSelected(null) }} />
            ))}
          </div>

          {current && (
            <div className="stepper">
              <button onClick={() => goToStep(step - 1)} disabled={step === 0} aria-label="Previous step">←</button>
              <div className="step-text">
                <span className="muted small">Step {step + 1} of {steps.length} · Level {current.floor}</span>
                <strong>{current.text}</strong>
              </div>
              <button className="primary" onClick={() => goToStep(step + 1)} disabled={step === steps.length - 1}>Next →</button>
            </div>
          )}
        </section>

        <aside>
          {!plan && (
            <>
              <QuickStart map={map} form={form} onChange={setForm} onSubmit={() => startNew(form)} busy={busy} />
              <div className="examples">
                <span className="muted small">Or try an example:</span>
                {PRESETS.map((p) => <button key={p.name} title={p.note} onClick={() => startNew(p.form)}>{p.name}</button>)}
              </div>
            </>
          )}
          {error && <p className="error">{error}</p>}
          {plan && (
            <TripPanel plan={plan} done={done} clock={progress?.clock ?? null} lines={lines} busy={busy}
              startTime={progress?.clock ?? form.startTime} deadline={form.deadline}
              startName={startName} exitName={`the ${entranceName(form.startNode).toLowerCase()}`}
              activeLeg={current?.leg ?? -1}
              onFocusLeg={(leg) => goToStep(steps.findIndex((s) => s.leg === leg))}
              onDone={markDone}
              onClockChange={(t) => progress && setProgress({ ...progress, clock: t })}
              onReplan={() => progress && run(form, progress)} />
          )}
          <details className="more">
            <summary>{plan ? 'Change the details' : 'More options'}</summary>
            <p className="muted small">Pick the entrance, exact times, which stores are allowed and how long to stay. Or type one sentence.</p>
            <div className="tabs">
              <button className={tab === 'form' ? 'on' : ''} onClick={() => setTab('form')}>Form</button>
              <button className={tab === 'sentence' ? 'on' : ''} onClick={() => setTab('sentence')}>One sentence</button>
            </div>
            {tab === 'form'
              ? <TripFormPanel map={map} form={form} onChange={setForm} onSubmit={() => startNew(form)} busy={busy} />
              : <SentenceInput form={form} onParsed={(f) => { setTab('form'); startNew(f) }} />}
          </details>
          <DemoTools map={map} onSent={() => setTimeout(refreshLines, 800)} />
        </aside>
      </main>

      <footer>Opening hours as of {map.hoursDate} · lines refresh every 5 s · the map is a simplified drawing, not to scale</footer>
    </div>
  )
}
