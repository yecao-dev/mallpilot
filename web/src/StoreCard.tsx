import { useState } from 'react'
import { postReport } from './api'
import { categoryLook } from './categories'
import { XP_SCOUT } from './game'
import type { StoreInfo, StoreStatus } from './types'

const CHOICES: { label: string; min: number }[] = [
  { label: 'No line', min: 0 }, { label: '~10 min', min: 10 }, { label: '~20 min', min: 20 }, { label: '30+ min', min: 30 },
]

/** "Reported about 20 min, 4 min ago", "Demo: no line", or "No recent report". */
export function lineText(s?: StoreStatus): string {
  if (!s || s.source === 'UNKNOWN') return 'No recent report'
  const what = s.waitMin === 0 ? 'no line' : `about ${s.waitMin} min`
  const when = s.ageMin === 0 ? 'just now' : `${s.ageMin} min ago`
  return s.source === 'DEMO' ? `Demo: ${what}` : `Reported ${what}, ${when}`
}

interface Props {
  store: StoreInfo
  line?: StoreStatus
  /** This store is already the one chosen for its category. */
  inTrip: boolean
  onToggleTrip: () => void
  /** Called after a report was sent; `fresh` is false when the server had it already. */
  onReported: (fresh: boolean) => void
  onClose: () => void
}

/** The card that opens when you tap a store on the map: its hours, the line, one-tap reporting, add to trip. */
export function StoreCard({ store, line, inTrip, onToggleTrip, onReported, onClose }: Props) {
  const [msg, setMsg] = useState<string | null>(null)
  const cat = categoryLook(store.category)

  const report = async (min: number) => {
    try {
      const r = await postReport(store.id, min)
      setMsg(r.duplicate ? 'Already received.' : `Thanks, scout! +${XP_SCOUT} XP. It shows up on the map in a few seconds.`)
      onReported(!r.duplicate)
    } catch (e) {
      setMsg(e instanceof Error ? e.message : String(e))
    }
  }

  return (
    <div className="card-body" role="dialog" aria-label={store.name}>
      <button className="card-close" aria-label="Close" onClick={onClose}>×</button>
      <div className="card-title">
        <span className="cat-dot" style={{ background: cat.tint, borderColor: cat.color }}>{cat.icon}</span>
        <div>
          <strong>{store.name}</strong>
          <div className="muted small">{cat.label} · Level {store.floor} · open {store.open}–{store.close}</div>
        </div>
      </div>
      <div className="card-line">{lineText(line)}</div>
      <div className="card-ask">Are you there? How long is the line?</div>
      <div className="report-buttons">
        {CHOICES.map((c) => <button key={c.min} onClick={() => report(c.min)}>{c.label}</button>)}
      </div>
      {msg && <p className="muted small card-msg">{msg}</p>}
      <button className={inTrip ? 'card-trip on' : 'card-trip primary'} onClick={onToggleTrip}>
        {inTrip ? '✓ In my run (tap to remove)' : `Add ${store.name} to my run`}
      </button>
    </div>
  )
}
