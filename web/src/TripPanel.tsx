import type { PlanResponse, PlanStop } from './types'

/** The itinerary: one card per stop with every minute accounted for, then the exit line. */
export function TripPanel({ plan }: { plan: PlanResponse }) {
  if (plan.status === 'INFEASIBLE_HOURS') {
    return (
      <div className="result bad">
        <strong>These stops can't all be finished within opening hours.</strong>
        <p>Leaving later won't help. Remove a stop or allow another store.</p>
      </div>
    )
  }
  return (
    <div>
      <ol className="stops">
        {plan.stops.map((s, i) => (
          <li key={s.group}>
            <div className="stop-head"><span className="badge">{i + 1}</span> {s.storeName} <span className="muted">({s.group})</span></div>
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
          ? <>{hasUnknownQueue(plan) ? 'If there are no lines, ' : ''}<strong>{plan.slackMin} min</strong> to spare.</>
          : <>That's about <strong>{plan.lateMin} min late</strong>.</>}
      </div>
      {plan.assumptions.length > 0 && (
        <ul className="assumptions">{plan.assumptions.map((a) => <li key={a}>{a}</li>)}</ul>
      )}
      <p className="muted small">Checked {plan.routesTried} possible routes · {plan.floorChanges} floor changes</p>
    </div>
  )
}

function queueText(s: PlanStop): string {
  switch (s.queueSource) {
    case 'REPORT': return `line ~${s.queueMin} min (reported ${s.reportAgeMin} min ago)`
    case 'DEMO': return `line ${s.queueMin} min (demo)`
    default: return s.queueMin > 0 ? `line unknown, assumed ${s.queueMin} min` : 'line unknown'
  }
}

const hasUnknownQueue = (p: PlanResponse) => p.stops.some((s) => s.queueSource === 'UNKNOWN')
