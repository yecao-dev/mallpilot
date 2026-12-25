import type { MallMap, NeedInput, PlanMode, PlanRequest } from './types'
import { entranceName } from './names'

/** Everything the form edits. Converted to a PlanRequest by toRequest(). */
export interface TripForm {
  startNode: string
  startTime: string
  deadline: string
  needs: NeedInput[]
  keepOrder: boolean
  mode: PlanMode
  conservative: boolean
}

/** Replanning mid-trip: start where you stand, at the current time, skipping what is done. */
export interface Progress { atNode: string; clock: string; completed: string[] }

export function toRequest(f: TripForm, progress?: Progress): PlanRequest {
  const groups = f.needs.map((n) => n.group)
  return {
    startNode: progress?.atNode ?? f.startNode,
    endNode: f.startNode, // leave through the entrance you came in by
    startTime: progress?.clock ?? f.startTime,
    deadline: f.deadline,
    needs: f.needs,
    order: f.keepOrder && groups.length > 1 ? [groups] : [],
    completed: progress?.completed ?? [],
    mode: progress ? 'LIVE' : f.mode, // replanning means you are in the mall
    conservative: f.conservative,
  }
}

interface Props {
  map: MallMap
  form: TripForm
  onChange: (f: TripForm) => void
  onSubmit: () => void
  busy: boolean
}

/** The "Form" input: pick categories, the stores allowed for each, and how long to stay. No AI involved. */
export function TripFormPanel({ map, form, onChange, onSubmit, busy }: Props) {
  const categories = [...new Set(map.stores.map((s) => s.category))]
  const entrances = map.nodes.filter((n) => n.type === 'ENTRANCE')
  const set = (patch: Partial<TripForm>) => onChange({ ...form, ...patch })
  const needOf = (cat: string) => form.needs.find((n) => n.group === cat)

  const toggleCategory = (cat: string) => {
    if (needOf(cat)) {
      set({ needs: form.needs.filter((n) => n.group !== cat) })
    } else {
      const stores = map.stores.filter((s) => s.category === cat)
      set({ needs: [...form.needs, { group: cat, candidates: stores.slice(0, 3).map((s) => s.id), dwellMin: null }] })
    }
  }
  const updateNeed = (cat: string, patch: Partial<NeedInput>) =>
    set({ needs: form.needs.map((n) => (n.group === cat ? { ...n, ...patch } : n)) })
  const move = (i: number, d: -1 | 1) => {
    const next = [...form.needs]
    ;[next[i], next[i + d]] = [next[i + d], next[i]]
    set({ needs: next })
  }

  return (
    <form className="trip-form" onSubmit={(e) => { e.preventDefault(); onSubmit() }}>
      <div className="row">
        <label>Start at
          <select value={form.startNode} onChange={(e) => set({ startNode: e.target.value })}>
            {entrances.map((n) => <option key={n.id} value={n.id}>{entranceName(n.id)} (L{n.floor})</option>)}
          </select>
        </label>
        <label>From <input type="time" value={form.startTime} onChange={(e) => set({ startTime: e.target.value })} /></label>
        <label>Leave by <input type="time" value={form.deadline} onChange={(e) => set({ deadline: e.target.value })} /></label>
      </div>

      <div className="cats">
        {categories.map((c) => (
          <label key={c} className={needOf(c) ? 'chip on' : 'chip'}>
            <input type="checkbox" checked={!!needOf(c)} onChange={() => toggleCategory(c)} /> {c}
          </label>
        ))}
      </div>

      {form.needs.map((n, i) => (
        <div key={n.group} className="need">
          <div className="need-head">
            <strong>{i + 1}. {n.group}</strong>
            <span>
              <button type="button" disabled={i === 0} onClick={() => move(i, -1)}>↑</button>
              <button type="button" disabled={i === form.needs.length - 1} onClick={() => move(i, 1)}>↓</button>
            </span>
          </div>
          {map.stores.filter((s) => s.category === n.group).map((s) => (
            <label key={s.id} className="cand">
              <input type="checkbox" checked={n.candidates.includes(s.id)}
                onChange={(e) => updateNeed(n.group, {
                  candidates: e.target.checked ? [...n.candidates, s.id] : n.candidates.filter((x) => x !== s.id),
                })} />
              {s.name} <span className="muted">L{s.floor} · {s.open}–{s.close}</span>
            </label>
          ))}
          <label className="dwell">Stay
            <input type="number" min={0} max={180} placeholder="default" value={n.dwellMin ?? ''}
              onChange={(e) => updateNeed(n.group, { dwellMin: e.target.value === '' ? null : Number(e.target.value) })} /> min
          </label>
        </div>
      ))}

      <label><input type="checkbox" checked={form.keepOrder} onChange={(e) => set({ keepOrder: e.target.checked })} /> Visit in this order</label>
      <div className="row">
        <label><input type="radio" checked={form.mode === 'PLAN_AHEAD'} onChange={() => set({ mode: 'PLAN_AHEAD' })} /> Planning ahead</label>
        <label><input type="radio" checked={form.mode === 'LIVE'} onChange={() => set({ mode: 'LIVE' })} /> I'm in the mall (use live lines)</label>
      </div>
      <label><input type="checkbox" checked={form.conservative} onChange={(e) => set({ conservative: e.target.checked })} /> Conservative: assume 10 min line where unknown</label>
      <button type="submit" className="primary" disabled={busy || form.needs.length === 0}>{busy ? 'Planning…' : 'Plan my trip'}</button>
    </form>
  )
}
