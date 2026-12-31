import type { CSSProperties } from 'react'
import { rankOf, XP_STAGE, XP_STAR, type Player } from './game'
import { Stars } from './Hud'

const COLORS = ['#fbbf24', '#f472b6', '#34d399', '#60a5fa', '#a78bfa', '#fb923c']

/** A burst of paper bits. Pure CSS; give it a new key to fire it again. */
export function Confetti({ pieces = 44 }: { pieces?: number }) {
  return (
    <div className="confetti" aria-hidden="true">
      {Array.from({ length: pieces }, (_, i) => {
        // Spread them with simple arithmetic instead of Math.random so a re-render does not reshuffle them.
        const angle = (i / pieces) * Math.PI * 2 + (i % 3) * 0.4
        const reach = 90 + ((i * 37) % 120)
        const style = {
          '--dx': `${Math.round(Math.cos(angle) * reach)}px`,
          '--dy': `${Math.round(Math.sin(angle) * reach - 60)}px`,
          '--spin': `${(i % 2 ? 1 : -1) * (240 + (i * 53) % 360)}deg`,
          background: COLORS[i % COLORS.length],
          animationDelay: `${(i % 5) * 25}ms`,
        } as CSSProperties
        return <span key={i} style={style} />
      })}
    </div>
  )
}

/** "Stage 1 cleared!" over the map for a moment. */
export function StageToast({ title, sub }: { title: string; sub: string }) {
  return (
    <div className="toast" role="status">
      <Confetti />
      <div className="toast-card">
        <span className="toast-star">⭐</span>
        <strong>{title}</strong>
        <span>{sub}</span>
      </div>
    </div>
  )
}

export interface FinishInfo { stars: number; exitAt: string; deadline: string; slackMin: number | null; lateMin: number | null; stages: number }

const HEADLINE = ['Run over', 'Finished, a bit late', 'Made it on time!', 'Perfect run!']

/** The score screen after walking out of the exit. */
export function FinishScreen({ info, player, onAgain }: { info: FinishInfo; player: Player; onAgain: () => void }) {
  const gained = info.stages * XP_STAGE + info.stars * XP_STAR
  const rank = rankOf(player.xp)
  return (
    <div className="finish-backdrop">
      <div className="finish" role="dialog" aria-modal="true" aria-label="Run complete">
        <Confetti pieces={70} />
        <div className="finish-avatar">{player.avatar}</div>
        <Stars count={info.stars} big />
        <h2>{HEADLINE[info.stars]}</h2>
        <p>
          Out at <strong>{info.exitAt}</strong>, {info.lateMin ? `about ${info.lateMin} min after ${info.deadline}`
            : `${info.slackMin ?? 0} min before ${info.deadline}`}.
        </p>
        <dl className="finish-stats">
          <div><dt>Stages cleared</dt><dd>{info.stages}</dd></div>
          <div><dt>XP earned</dt><dd>+{gained}</dd></div>
          <div><dt>Rank</dt><dd>{rank.name}</dd></div>
        </dl>
        <p className="muted small">3 stars: out with 5+ min to spare · 2 stars: out on time · 1 star: late</p>
        <button className="go big" onClick={onAgain} autoFocus>Play again</button>
      </div>
    </div>
  )
}
