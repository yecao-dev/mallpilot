import { useState } from 'react'
import { postDemoQueue, postReport } from './api'
import type { MallMap, StoreStatus } from './types'

const CHOICES: { label: string; min: number }[] = [
  { label: 'No line', min: 0 }, { label: '10', min: 10 }, { label: '20', min: 20 }, { label: '30+', min: 30 },
]

export function lineText(s?: StoreStatus): string {
  if (!s || s.source === 'UNKNOWN') return 'No recent report'
  const what = s.waitMin === 0 ? 'no line' : `about ${s.waitMin} min`
  const when = s.ageMin === 0 ? 'just now' : `${s.ageMin} min ago`
  return s.source === 'DEMO' ? `Demo: ${what}` : `Reported ${what}, ${when}`
}

interface Props {
  map: MallMap
  lines: Map<string, StoreStatus>
  onReported: () => void
}

/** "Lines right now": every store's latest report, one-tap reporting, and the demo console. */
export function LinesPanel({ map, lines, onReported }: Props) {
  const [msg, setMsg] = useState<string | null>(null)
  const [demoStore, setDemoStore] = useState(map.stores[0]?.id ?? '')
  const [demoWait, setDemoWait] = useState(30)

  const report = async (storeId: string, min: number) => {
    try {
      const r = await postReport(storeId, min)
      setMsg(r.duplicate ? 'Already received.' : 'Thanks! Received, it will show up in a few seconds.')
      onReported()
    } catch (e) {
      setMsg(e instanceof Error ? e.message : String(e))
    }
  }

  const demo = async () => {
    await postDemoQueue(demoStore, demoWait)
    setMsg('Demo value sent through the same report pipeline.')
    onReported()
  }

  return (
    <details className="lines" open>
      <summary>Lines right now</summary>
      {msg && <p className="muted small">{msg}</p>}
      <ul>
        {map.stores.map((s) => (
          <li key={s.id}>
            <div><strong>{s.name}</strong> <span className="muted small">{lineText(lines.get(s.nodeId))}</span></div>
            <div className="report-buttons">
              {CHOICES.map((c) => <button key={c.min} onClick={() => report(s.id, c.min)}>{c.label}</button>)}
            </div>
          </li>
        ))}
      </ul>
      <div className="demo-console">
        <strong>Demo console</strong>{' '}
        <select value={demoStore} onChange={(e) => setDemoStore(e.target.value)}>
          {map.stores.map((s) => <option key={s.id} value={s.id}>{s.name}</option>)}
        </select>{' '}
        <select value={demoWait} onChange={(e) => setDemoWait(Number(e.target.value))}>
          {CHOICES.map((c) => <option key={c.min} value={c.min}>{c.min} min</option>)}
        </select>{' '}
        <button onClick={demo}>Set (demo)</button>
        <p className="muted small">Marked "demo", never shown as a real report.</p>
      </div>
    </details>
  )
}
