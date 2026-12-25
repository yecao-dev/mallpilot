import type { PlanResponse, PlanStop, StoreStatus } from './types'

export interface DoneStop { group: string; storeName: string; leave: string }

interface Props {
  plan: PlanResponse
  done: DoneStop[]
  clock: string | null
  lines: Map<string, StoreStatus>
  onDone: (s: PlanStop) => void
  onClockChange: (t: string) => void
  onReplan: () => void
  busy: boolean
}

/** The itinerary: finished stops, then one card per remaining stop, then the exit line and replan controls. */
export function TripPanel({ plan, done, clock, lines, onDone, onClockChange, onReplan, busy }: Props) {
  // A report newer than the one this plan used: worth telling the user, they may want to replan.
  const changed = plan.stops.filter((s) => {
    const now = lines.get(s.storeId)
    return now && now.source !== 'UNKNOWN' && (now.waitMin !== s.queueMin || s.queueSource === 'UNKNOWN')
  })

  return (
    <div>
      {done.length > 0 && (
        <ul className="done">
          {done.map((d) => <li key={d.group}>✓ {d.storeName} <span className="muted">({d.group}, left {d.leave})</span></li>)}
        </ul>
      )}

      {changed.map((s) => (
        <div key={s.storeId} className="result warn">
          New report: <strong>{s.storeName}</strong> now has {lines.get(s.storeId)!.waitMin === 0
            ? 'no line' : `about ${lines.get(s.storeId)!.waitMin} min`} ({lines.get(s.storeId)!.source === 'DEMO'
            ? 'demo' : `${lines.get(s.storeId)!.ageMin} min ago`}). Replan from where you are?
        </div>
      ))}

      {plan.status === 'INFEASIBLE_HOURS' ? (
        <div className="result bad">
          <strong>These stops can't all be finished within opening hours.</strong>
          <p>Leaving later won't help. Remove a stop or allow another store.</p>
        </div>
      ) : (
        <>
          <ol className="stops">
            {plan.stops.map((s, i) => (
              <li key={s.group}>
                <div className="stop-head">
                  <span><span className="badge">{i + 1}</span> {s.storeName} <span className="muted">({s.group})</span></span>
                  {i === 0 && <button onClick={() => onDone(s)}>Done</button>}
                </div>
                <div className="stop-times">
                  <span>walk {s.walkMin} min</span>
                  <span>arrive {s.arrive}</span>
                  {s.waitOpenMin > 0 && <span>wait {s.waitOpenMin} min for opening</span>}
                  <span>{queueText(s)}</span>
                  <span>stay {s.dwellMin} min</span>
                  <span>leave {s.leave}</span>
                </div>
              </li>
            ))}
          </ol>
          <div className={plan.status === 'OK' ? 'result good' : 'result warn'}>
            Reach the exit at <strong>{plan.arriveExit}</strong>.{' '}
            {plan.status === 'OK'
              ? <>{plan.stops.some((s) => s.queueSource === 'UNKNOWN') ? 'If there are no lines, ' : ''}
                  <strong>{plan.slackMin} min</strong> to spare.</>
              : <>That's about <strong>{plan.lateMin} min late</strong>.</>}
          </div>
        </>
      )}

      {done.length > 0 && (
        <div className="replan">
          <label>Current time <input type="time" value={clock ?? ''} onChange={(e) => onClockChange(e.target.value)} /></label>
          <button className="primary" disabled={busy} onClick={onReplan}>Replan from here</button>
        </div>
      )}

      {plan.assumptions.length > 0 && (
        <ul className="assumptions">{plan.assumptions.map((a) => <li key={a}>{a}</li>)}</ul>
      )}
      <p className="muted small">Checked {plan.routesTried} possible routes · {plan.floorChanges} floor {plan.floorChanges === 1 ? 'change' : 'changes'}</p>
    </div>
  )
}

function queueText(s: PlanStop): string {
  switch (s.queueSource) {
    case 'REPORT': return `line ~${s.queueMin} min (reported ${s.reportAgeMin === 0 ? 'just now' : `${s.reportAgeMin} min ago`})`
    case 'DEMO': return `line ${s.queueMin} min (demo)`
    default: return s.queueMin > 0 ? `line unknown, assumed ${s.queueMin} min` : 'line unknown'
  }
}
