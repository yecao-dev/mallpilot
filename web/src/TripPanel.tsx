import type { CSSProperties } from 'react'
import { categoryLook } from './categories'
import { Stars } from './Hud'
import { toMinutes } from './time'
import type { PlanResponse, PlanStop, StoreStatus } from './types'

export interface DoneStop { group: string; storeId: string; storeName: string; leave: string }

interface Props {
  plan: PlanResponse
  done: DoneStop[]
  /** When this plan starts: the trip's start time, or the current time after a replan. */
  startTime: string
  deadline: string
  /** Where the plan starts and ends, in words. */
  startName: string
  exitName: string
  clock: string | null
  lines: Map<string, StoreStatus>
  /** The leg the walk-through is on, so its row can be marked. */
  activeLeg: number
  /** Stars this plan would earn at the exit. */
  stars: number
  onFocusLeg: (leg: number) => void
  onDone: (s: PlanStop) => void
  onClockChange: (t: string) => void
  onReplan: () => void
  busy: boolean
}

/** The run as a star forecast, a time bar and a list of stages. Tapping a row shows that part of the route on the map. */
export function TripPanel(p: Props) {
  const { plan, done, lines } = p
  // A report newer than the one this plan used: worth telling the user, they may want to replan.
  const changed = plan.stops.filter((s) => {
    const now = lines.get(s.storeId)
    return now && now.source !== 'UNKNOWN' && (now.waitMin !== s.queueMin || s.queueSource === 'UNKNOWN')
  })
  const assumesNoLines = plan.stops.some((s) => s.queueSource === 'UNKNOWN')

  return (
    <div className="trip">
      {plan.status === 'INFEASIBLE_HOURS' ? (
        <div className="verdict bad">
          <Stars count={0} />
          <strong>These stops can't all be finished within opening hours.</strong>
          <p>Leaving later won't help. Remove a stop or allow another store.</p>
        </div>
      ) : (
        <>
          <div className={plan.status === 'OK' ? 'verdict good' : 'verdict warn'}>
            <Stars count={p.stars} />
            {plan.status === 'OK'
              ? <><span className="verdict-big">{plan.slackMin} min to spare</span>{assumesNoLines ? ' if there are no lines' : ''}</>
              : <span className="verdict-big">About {plan.lateMin} min late</span>}
            <div>Reach the exit at <strong>{plan.arriveExit}</strong>, you need to be out by {p.deadline}.</div>
          </div>
          <TimeBar plan={plan} startTime={p.startTime} deadline={p.deadline} />
        </>
      )}

      {changed.map((s) => {
        const now = lines.get(s.storeId)!
        // A longer line than the plan counted on is a roadblock; a shorter one is good news. Both are worth a replan.
        const worse = (now.waitMin ?? 0) > s.queueMin
        return (
          <div key={s.storeId} className={worse ? 'notice roadblock' : 'notice shortcut'}>
            <span className="notice-icon">{worse ? '🚧' : '✨'}</span>
            <div>
              <strong>{worse ? 'Roadblock!' : 'Good news:'}</strong> {s.storeName} now has {now.waitMin === 0
                ? 'no line' : `about ${now.waitMin} min of line`} ({now.source === 'DEMO' ? 'demo' : now.ageMin === 0 ? 'just now' : `${now.ageMin} min ago`}).
            </div>
            <button className="primary" disabled={p.busy} onClick={p.onReplan}>{worse ? 'Find a way around' : 'Replan'}</button>
          </div>
        )
      })}

      {plan.status !== 'INFEASIBLE_HOURS' && (
        <ol className="timeline">
          {done.map((d) => (
            <li key={d.group} className="tl-done">
              <span className="tl-mark">✓</span>
              <div>{d.storeName} cleared <span className="muted">left {d.leave}</span></div>
            </li>
          ))}
          <li className="tl-end">
            <span className="tl-mark tl-dot" />
            <div><span className="tl-time">{p.startTime}</span> Start at {p.startName}</div>
          </li>
          {plan.stops.map((s, i) => {
            const look = categoryLook(s.group)
            return (
              <li key={s.group} className={p.activeLeg === i ? 'tl-stop active' : 'tl-stop'}
                style={{ '--cat': look.color, '--tint': look.tint } as CSSProperties}>
                <span className="tl-mark tl-num">{done.length + i + 1}</span>
                <div className="tl-card" role="button" tabIndex={0} aria-label={`Show the way to ${s.storeName} on the map`}
                  onClick={() => p.onFocusLeg(i)}
                  onKeyDown={(e) => { if (e.key === 'Enter' || e.key === ' ') { e.preventDefault(); p.onFocusLeg(i) } }}>
                  <div className="tl-head">
                    <span><span className="tl-stage">Stage {done.length + i + 1}</span> <span className="tl-icon">{look.icon}</span> <strong>{s.storeName}</strong></span>
                    {i === 0 && <button onClick={(e) => { e.stopPropagation(); p.onDone(s) }}>Clear ⭐</button>}
                  </div>
                  <div className="tl-facts">
                    <span>walk {s.walkMin} min</span>
                    <span>arrive {s.arrive}</span>
                    {s.waitOpenMin > 0 && <span>wait {s.waitOpenMin} min for opening</span>}
                    <span>{queueText(s)}</span>
                    <span>stay {s.dwellMin} min</span>
                    <span>leave {s.leave}</span>
                  </div>
                </div>
              </li>
            )
          })}
          <li className={p.activeLeg === plan.stops.length ? 'tl-end active' : 'tl-end'}>
            <span className="tl-mark tl-dot" />
            <div className="tl-exit" role="button" tabIndex={0} onClick={() => p.onFocusLeg(plan.stops.length)}
              onKeyDown={(e) => { if (e.key === 'Enter' || e.key === ' ') { e.preventDefault(); p.onFocusLeg(plan.stops.length) } }}>
              <span className="tl-time">{plan.arriveExit}</span> 🏁 Out through {p.exitName}
            </div>
          </li>
        </ol>
      )}

      {done.length > 0 && (
        <div className="replan">
          <label>Current time <input id="replan-clock" type="time" value={p.clock ?? ''} onChange={(e) => p.onClockChange(e.target.value)} /></label>
          <button className="primary" disabled={p.busy} onClick={p.onReplan}>Replan from here</button>
        </div>
      )}

      {plan.assumptions.length > 0 && (
        <ul className="assumptions">{plan.assumptions.map((a) => <li key={a}>{a}</li>)}</ul>
      )}
      <p className="muted small">Checked {plan.routesTried} possible routes · {plan.floorChanges} floor {plan.floorChanges === 1 ? 'change' : 'changes'}</p>
    </div>
  )
}

/**
 * The whole trip on one bar: grey = walking, amber = waiting, colour = time in a store, then green for the
 * minutes left over (or red for the minutes past the deadline).
 */
function TimeBar({ plan, startTime, deadline }: { plan: PlanResponse; startTime: string; deadline: string }) {
  if (!plan.arriveExit) return null
  const start = toMinutes(startTime), limit = toMinutes(deadline), exit = toMinutes(plan.arriveExit)
  const parts: { minutes: number; className: string; color?: string; title: string }[] = []
  for (const s of plan.stops) {
    parts.push({ minutes: s.walkMin, className: 'tb-walk', title: `Walk ${s.walkMin} min` })
    const wait = s.waitOpenMin + s.queueMin
    if (wait > 0) parts.push({ minutes: wait, className: 'tb-wait', title: `Wait ${wait} min at ${s.storeName}` })
    parts.push({ minutes: s.dwellMin, className: 'tb-stay', color: categoryLook(s.group).color, title: `${s.storeName} ${s.dwellMin} min` })
  }
  const lastLeave = plan.stops.length ? toMinutes(plan.stops[plan.stops.length - 1].leave) : start
  parts.push({ minutes: Math.max(0, exit - lastLeave), className: 'tb-walk', title: `Walk to the exit ${exit - lastLeave} min` })
  if (limit > exit) parts.push({ minutes: limit - exit, className: 'tb-spare', title: `${limit - exit} min to spare` })
  const span = Math.max(limit, exit) - start
  if (span <= 0) return null

  return (
    <div className="timebar" aria-label="How the time is spent">
      <div className="tb-track">
        {parts.filter((x) => x.minutes > 0).map((x, i) => (
          <span key={i} className={`tb-part ${x.className}`} title={x.title} style={{ flexGrow: x.minutes, background: x.color }} />
        ))}
        {exit > limit && <span className="tb-limit" style={{ left: `${(limit - start) / span * 100}%` }} />}
      </div>
      <div className="tb-labels"><span>{startTime}</span><span>out by {deadline}</span></div>
      <div className="tb-key">
        <span style={{ '--k': '#98a2b3' } as CSSProperties}>walking</span>
        {parts.some((x) => x.className === 'tb-wait') && <span style={{ '--k': '#f5b82e' } as CSSProperties}>waiting</span>}
        <span style={{ '--k': '#475467' } as CSSProperties}>in a store (its colour)</span>
        {limit > exit && <span style={{ '--k': '#7ad68f' } as CSSProperties}>spare</span>}
        {exit > limit && <span style={{ '--k': '#cf222e' } as CSSProperties}>past your time</span>}
      </div>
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
