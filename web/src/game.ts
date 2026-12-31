import { useCallback, useState } from 'react'
import type { PlanResponse } from './types'

// The game layer sits on top of the planner. It never changes a route or a time, it only scores them.
export const XP_STAGE = 100 // clearing a store
export const XP_STAR = 50 // per star at the exit
export const XP_SCOUT = 20 // reporting a line

export const AVATARS = ['🦊', '🐼', '🐸', '🐯', '🐰', '🤖']

/** 3 stars: out with 5+ minutes to spare. 2: out on time. 1: you finish, but late. 0: can't be done today. */
export function starsFor(plan: PlanResponse): 0 | 1 | 2 | 3 {
  if (plan.status === 'INFEASIBLE_HOURS') return 0
  if (plan.status === 'LATE') return 1
  return (plan.slackMin ?? 0) >= 5 ? 3 : 2
}

const RANKS = [
  { at: 0, name: 'Rookie' },
  { at: 300, name: 'Explorer' },
  { at: 800, name: 'Pathfinder' },
  { at: 1500, name: 'Mall Pro' },
]

export interface Rank { name: string; level: number; from: number; next: number | null }

export function rankOf(xp: number): Rank {
  let i = 0
  while (i + 1 < RANKS.length && xp >= RANKS[i + 1].at) i++
  return { name: RANKS[i].name, level: i + 1, from: RANKS[i].at, next: RANKS[i + 1]?.at ?? null }
}

export interface Player { xp: number; avatar: string }

const KEY = 'mallpilot.player'

function load(): Player {
  try {
    const saved = JSON.parse(localStorage.getItem(KEY) ?? 'null')
    if (saved && typeof saved.xp === 'number' && AVATARS.includes(saved.avatar)) return saved
  } catch { /* private mode or a broken value: start fresh */ }
  return { xp: 0, avatar: AVATARS[0] }
}

/** XP and avatar live in this browser only (localStorage). There are no accounts and nothing is sent to the server. */
export function usePlayer() {
  const [player, setPlayer] = useState<Player>(load)
  const update = useCallback((change: (p: Player) => Player) => {
    setPlayer((p) => {
      const next = change(p)
      try { localStorage.setItem(KEY, JSON.stringify(next)) } catch { /* still works for this visit */ }
      return next
    })
  }, [])
  const addXp = useCallback((n: number) => update((p) => ({ ...p, xp: p.xp + n })), [update])
  const setAvatar = useCallback((avatar: string) => update((p) => ({ ...p, avatar })), [update])
  return { player, addXp, setAvatar }
}
