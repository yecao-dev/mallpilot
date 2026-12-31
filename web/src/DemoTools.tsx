import { useState } from 'react'
import { postDemoQueue } from './api'
import type { MallMap } from './types'

/** Lets a visitor fake a line without being in the mall. It goes through the same pipeline, labelled "demo". */
export function DemoTools({ map, onSent }: { map: MallMap; onSent: () => void }) {
  const [store, setStore] = useState(map.stores[0]?.id ?? '')
  const [wait, setWait] = useState(30)
  const [msg, setMsg] = useState<string | null>(null)

  const send = async () => {
    try {
      await postDemoQueue(store, wait)
      setMsg('Sent. It is marked "demo" on the map.')
      onSent()
    } catch (e) {
      setMsg(e instanceof Error ? e.message : String(e))
    }
  }

  return (
    <details className="demo-tools">
      <summary>Demo tools</summary>
      <p className="muted small">Not in the mall? Set a pretend line here. It is labelled "demo" and never shown as a real report.</p>
      <div className="row">
        <select id="demo-store" aria-label="Store" value={store} onChange={(e) => setStore(e.target.value)}>
          {map.stores.map((s) => <option key={s.id} value={s.id}>{s.name}</option>)}
        </select>
        <select id="demo-wait" aria-label="Line length" value={wait} onChange={(e) => setWait(Number(e.target.value))}>
          {[0, 10, 20, 30].map((m) => <option key={m} value={m}>{m} min</option>)}
        </select>
        <button onClick={send}>Set (demo)</button>
      </div>
      {msg && <p className="muted small">{msg}</p>}
    </details>
  )
}
