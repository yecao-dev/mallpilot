import type { CSSProperties } from 'react'
import { categoryLook } from './categories'
import { rankOf, type Player } from './game'

/** Three stars, some of them lit. */
export function Stars({ count, big }: { count: number; big?: boolean }) {
  return (
    <span className={big ? 'stars big' : 'stars'} role="img" aria-label={`${count} of 3 stars`}>
      {[1, 2, 3].map((i) => <span key={i} className={i <= count ? 'star on' : 'star'} style={{ '--i': i } as CSSProperties}>★</span>)}
    </span>
  )
}

/** Avatar, rank and XP bar in the header. */
export function PlayerChip({ player }: { player: Player }) {
  const rank = rankOf(player.xp)
  const filled = rank.next === null ? 1 : (player.xp - rank.from) / (rank.next - rank.from)
  return (
    <div className="player" title="Saved in this browser only">
      <span className="player-avatar">{player.avatar}</span>
      <div className="player-info">
        <span className="player-rank">Rank {rank.level} · {rank.name}</span>
        <span className="xp-bar"><span style={{ width: `${Math.round(filled * 100)}%` }} /></span>
        <span className="player-xp">{player.xp}{rank.next === null ? '' : ` / ${rank.next}`} XP</span>
      </div>
    </div>
  )
}

export interface TrackStage { key: string; name: string; category: string; state: 'cleared' | 'current' | 'ahead' }

interface TrackProps {
  stages: TrackStage[]
  /** All stores are cleared and only the walk to the exit is left. */
  exitNext: boolean
  stars: number
  /** Called with the index among the stages that are not cleared yet; stages.length means the exit. */
  onPick: (remainingIndex: number) => void
}

/** The run as a row of stages: cleared ones ticked, the current one bouncing, then the finish flag. */
export function StageTrack({ stages, exitNext, stars, onPick }: TrackProps) {
  const cleared = stages.filter((l) => l.state === 'cleared').length
  return (
    <div className="track" aria-label="Stages of this run">
      <ol>
        <li className="track-node start"><span className="track-dot">🚩</span><span className="track-name">Start</span></li>
        {stages.map((l, i) => {
          const look = categoryLook(l.category)
          return (
            <li key={l.key} className={`track-node ${l.state}`} style={{ '--cat': look.color, '--tint': look.tint } as CSSProperties}>
              <button className="track-dot" disabled={l.state === 'cleared'} onClick={() => onPick(i - cleared)}
                aria-label={`Stage ${i + 1}, ${l.name}${l.state === 'cleared' ? ', cleared' : ''}`}>
                {l.state === 'cleared' ? '✓' : look.icon}
              </button>
              <span className="track-name"><b>Stage {i + 1}</b> {l.name}</span>
            </li>
          )
        })}
        <li className={exitNext ? 'track-node goal current' : 'track-node goal'}>
          <button className="track-dot" onClick={() => onPick(stages.length - cleared)} aria-label="Finish at the exit">🏁</button>
          <span className="track-name"><b>Finish</b> <Stars count={stars} /></span>
        </li>
      </ol>
    </div>
  )
}
