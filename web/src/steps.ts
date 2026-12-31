import type { MallMap, PlanResponse } from './types'

/** One instruction of the walk-through: a stretch of the route that stays on one floor. */
export interface Step {
  /** Node ids in walking order, all on `floor`. */
  nodes: string[]
  floor: number
  text: string
  /** Index of the stop this stretch leads to; stops.length means the walk to the exit. */
  leg: number
}

/**
 * Turns the planned route into "walk to the escalator", "go up to Level 2, then walk to Apple", and so on.
 * Each leg (to a stop, or to the exit) is cut wherever it changes floor.
 */
export function buildSteps(map: MallMap, plan: PlanResponse): Step[] {
  if (plan.status === 'INFEASIBLE_HOURS') return []
  const byId = new Map(map.nodes.map((n) => [n.id, n]))
  const liftWord = (id: string) => (byId.get(id)?.type === 'ESCALATOR' ? 'escalator' : 'elevator')
  const legs = [
    ...plan.stops.map((s) => ({ path: s.path, dest: s.storeName })),
    { path: plan.exitPath, dest: 'the exit' },
  ]

  const steps: Step[] = []
  legs.forEach((leg, legIndex) => {
    const runs: string[][] = []
    for (const id of leg.path) {
      const last = runs[runs.length - 1]
      if (last && byId.get(last[0])!.floor === byId.get(id)!.floor) last.push(id)
      else runs.push([id])
    }
    runs.forEach((nodes, k) => {
      const floor = byId.get(nodes[0])!.floor
      const isLast = k === runs.length - 1
      if (k === 0 && nodes.length < 2 && isLast) return // already standing there
      const target = isLast ? leg.dest : `the ${liftWord(nodes[nodes.length - 1])}`
      let text = `Walk to ${target}`
      if (k > 0) {
        const cameFrom = byId.get(runs[k - 1][0])!.floor
        const ride = `Take the ${liftWord(nodes[0])} ${floor > cameFrom ? 'up' : 'down'} to Level ${floor}`
        text = nodes.length < 2 && !isLast ? `${ride} and stay on` : `${ride}, then walk to ${target}`
      }
      steps.push({ nodes, floor, text, leg: legIndex })
    })
  })
  return steps
}
