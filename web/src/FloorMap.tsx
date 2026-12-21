import type { MallMap, MapNode } from './types'

/** One numbered stop on the route, already placed on a node. */
export interface RouteStop { nodeId: string; label: string }

interface Props {
  map: MallMap
  floor: number
  /** Full node sequence of the route across both floors (from the backend's predecessor paths). */
  path: string[]
  stops: RouteStop[]
}

const FLOOR_HEIGHT = 400

/**
 * Draws one floor as SVG. Coordinates come straight from nodes.csv (we drew them ourselves), so no map
 * library is needed. The route is split into runs of consecutive nodes on this floor; a run that leaves
 * the floor ends at an escalator or elevator, which we mark with an arrow.
 */
export function FloorMap({ map, floor, path, stops }: Props) {
  const byId = new Map(map.nodes.map((n) => [n.id, n]))
  const onFloor = (id: string) => byId.get(id)?.floor === floor
  const storeName = new Map(map.stores.map((s) => [s.nodeId, s.name]))

  // Split the path into same-floor runs; each run becomes one polyline.
  const runs: MapNode[][] = []
  let cur: MapNode[] = []
  for (const id of path) {
    if (onFloor(id)) {
      cur.push(byId.get(id)!)
    } else if (cur.length) {
      runs.push(cur)
      cur = []
    }
  }
  if (cur.length) runs.push(cur)

  // Where the route changes floor: a node on this floor directly before or after a node on the other floor.
  const transfers = new Set<string>()
  for (let i = 0; i + 1 < path.length; i++) {
    const a = byId.get(path[i])!, b = byId.get(path[i + 1])!
    if (a.floor !== b.floor) transfers.add(a.floor === floor ? a.id : b.id)
  }

  const nodes = map.nodes.filter((n) => n.floor === floor)
  const edges = map.edges.filter((e) => onFloor(e.from) && onFloor(e.to))

  return (
    <svg viewBox={`0 0 1000 ${FLOOR_HEIGHT}`} className="floor">
      <text x={12} y={28} className="floor-label">Level {floor}</text>

      {edges.map((e) => {
        const a = byId.get(e.from)!, b = byId.get(e.to)!
        return <line key={e.from + e.to} x1={a.x} y1={a.y} x2={b.x} y2={b.y} className="corridor" />
      })}

      {runs.map((run, i) => (
        <polyline key={i} points={run.map((n) => `${n.x},${n.y}`).join(' ')} className="route" />
      ))}

      {nodes.map((n) => <NodeMark key={n.id} node={n} name={storeName.get(n.id)} />)}

      {[...transfers].map((id) => {
        const n = byId.get(id)!
        return <text key={id} x={n.x + 14} y={n.y + 5} className="transfer">⇅</text>
      })}

      {stops.filter((s) => onFloor(s.nodeId)).map((s) => {
        const n = byId.get(s.nodeId)!
        return (
          <g key={s.label + s.nodeId}>
            <circle cx={n.x} cy={n.y} r={13} className="stop" />
            <text x={n.x} y={n.y + 5} className="stop-num">{s.label}</text>
          </g>
        )
      })}
    </svg>
  )
}

function NodeMark({ node, name }: { node: MapNode; name?: string }) {
  switch (node.type) {
    case 'STORE':
      return (
        <g>
          <rect x={node.x - 9} y={node.y - 9} width={18} height={18} rx={3} className="store" />
          <text x={node.x} y={node.y < 200 ? node.y - 16 : node.y + 28} className="store-name">{name}</text>
        </g>
      )
    case 'ESCALATOR':
      return <text x={node.x} y={node.y + 6} className="lift">{node.id.endsWith('UP') ? '▲' : '▼'}</text>
    case 'ELEVATOR':
      return <rect x={node.x - 7} y={node.y - 7} width={14} height={14} className="elevator" />
    case 'ENTRANCE':
      return <circle cx={node.x} cy={node.y} r={7} className="entrance" />
    default:
      return <circle cx={node.x} cy={node.y} r={3} className="corridor-node" />
  }
}
