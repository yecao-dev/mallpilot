import { useState } from 'react'
import { postParse } from './api'
import type { TripForm } from './TripFormPanel'

interface Props {
  form: TripForm
  onParsed: (f: TripForm) => void
}

/**
 * "One sentence" input: Claude turns the sentence into categories, order and a deadline; the code picks
 * the stores and the solver does the rest. Follow-up questions are answered by adding to the sentence.
 */
export function SentenceInput({ form, onParsed }: Props) {
  const [text, setText] = useState('Try headphones first, then eat. I need to leave by 3:10pm.')
  const [question, setQuestion] = useState<string | null>(null)
  const [answer, setAnswer] = useState('')
  const [msg, setMsg] = useState<string | null>(null)
  const [busy, setBusy] = useState(false)

  const send = async (sentence: string) => {
    setBusy(true)
    setMsg(null)
    try {
      const r = await postParse(sentence, form.startTime, form.startNode)
      if (r.type === 'REQUEST' && r.request) {
        setQuestion(null)
        onParsed({
          ...form,
          startTime: r.request.startTime.slice(0, 5),
          deadline: r.request.deadline.slice(0, 5),
          needs: r.request.needs,
          keepOrder: r.request.order.length > 0,
        })
      } else if (r.type === 'FOLLOW_UP') {
        setQuestion(r.question)
      } else {
        setMsg(r.message)
      }
    } catch (e) {
      setMsg(e instanceof Error ? e.message : String(e))
    } finally {
      setBusy(false)
    }
  }

  return (
    <div className="sentence">
      <textarea rows={2} value={text} maxLength={300} onChange={(e) => setText(e.target.value)} />
      <div className="row">
        <span className="muted small">Starting {form.startTime} at the entrance chosen in the form</span>
        <button className="primary" disabled={busy || !text.trim()} onClick={() => send(text)}>
          {busy ? 'Reading…' : 'Plan from sentence'}
        </button>
      </div>
      {question && (
        <div className="result warn">
          {question}
          <div className="row">
            <input value={answer} onChange={(e) => setAnswer(e.target.value)} placeholder="e.g. by 7pm" />
            <button disabled={!answer.trim()} onClick={() => { const t = `${text} ${answer}`; setText(t); setAnswer(''); send(t) }}>Answer</button>
          </div>
        </div>
      )}
      {msg && <p className="muted small">{msg}</p>}
      <p className="muted small">Uses Claude (5 per day per visitor). The form needs no AI.</p>
    </div>
  )
}
