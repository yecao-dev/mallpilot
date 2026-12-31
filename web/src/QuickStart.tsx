import type { CSSProperties } from 'react'
import { categoryLook } from './categories'
import { entranceName } from './names'
import { toClock, toMinutes } from './time'
import type { TripForm } from './TripFormPanel'
import type { MallMap } from './types'

const DURATIONS = [45, 70, 120]
const durationLabel = (m: number) => (m % 60 === 0 ? `${m / 60} hours` : `${m} min`)

interface Props {
  map: MallMap
  form: TripForm
  onChange: (f: TripForm) => void
  onSubmit: () => void
  busy: boolean
}

/** The first thing a visitor sees: two questions and one button. Everything else is under "More options". */
export function QuickStart({ map, form, onChange, onSubmit, busy }: Props) {
  const categories = [...new Set(map.stores.map((s) => s.category))]
  const minutes = toMinutes(form.deadline) - toMinutes(form.startTime)
  const storeName = new Map(map.stores.map((s) => [s.id, s.name]))

  const toggle = (cat: string) => {
    const has = form.needs.some((n) => n.group === cat)
    const all = map.stores.filter((s) => s.category === cat).map((s) => s.id)
    onChange({
      ...form,
      needs: has ? form.needs.filter((n) => n.group !== cat) : [...form.needs, { group: cat, candidates: all, dwellMin: null }],
    })
  }

  return (
    <div className="quick">
      <h2>Plan a mall trip that fits your time</h2>

      <div className="ask"><span className="ask-num">1</span> How long do you have?</div>
      <div className="choices">
        {DURATIONS.map((m) => (
          <button key={m} className={minutes === m ? 'choice on' : 'choice'} aria-pressed={minutes === m}
            onClick={() => onChange({ ...form, deadline: toClock(toMinutes(form.startTime) + m) })}>
            {durationLabel(m)}
          </button>
        ))}
      </div>
      <p className="muted small">
        Starting {form.startTime} at the {entranceName(form.startNode).toLowerCase()}, out by {form.deadline}.
      </p>

      <div className="ask"><span className="ask-num">2</span> What do you want to do? <span className="muted small">Tap in the order you want.</span></div>
      <div className="tiles">
        {categories.map((c) => {
          const look = categoryLook(c)
          const index = form.needs.findIndex((n) => n.group === c)
          const need = form.needs[index]
          const count = map.stores.filter((s) => s.category === c).length
          // When the visitor narrowed a category to one store from the map, say which.
          const note = need && need.candidates.length === 1 && count > 1 ? storeName.get(need.candidates[0]) : `${count} ${count === 1 ? 'store' : 'stores'}`
          return (
            <button key={c} className={need ? 'tile on' : 'tile'} aria-pressed={!!need} onClick={() => toggle(c)}
              style={{ '--cat': look.color, '--tint': look.tint } as CSSProperties}>
              {need && <span className="tile-order">{index + 1}</span>}
              <span className="tile-icon">{look.icon}</span>
              <span className="tile-name">{look.label}</span>
              <span className="tile-note">{note}</span>
            </button>
          )
        })}
      </div>

      <button className="primary big" disabled={busy || form.needs.length === 0} onClick={onSubmit}>
        {busy ? 'Planning…' : form.needs.length === 0 ? 'Pick at least one thing' : 'Plan my trip'}
      </button>
      <p className="muted small tip">Tip: tap any store on the map to see its line or add it to your trip.</p>
    </div>
  )
}
