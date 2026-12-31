import { useEffect, useRef, type KeyboardEvent, type ReactNode } from 'react'
import { categoryLook } from './categories'
import { entranceName, landmarkName } from './names'
import type { MallMap, MapNode, StoreInfo, StoreStatus } from './types'

/** One numbered stop on the route, already placed on a node. */
export interface RouteStop { nodeId: string; label: string }

interface Props {
  map: MallMap
  floor: number
  /** Full node sequence of the route across all floors (from the backend's predecessor paths). */
  path: string[]
  stops: RouteStop[]
  /** Live line per store node id. */
  lines?: Map<string, StoreStatus>
  /** The stretch of the route the walk-through is on. It is drawn strongly, the rest of the route lightly. */
  activeNodes?: string[]
  /** The player's piece, which walks the current stretch. */
  avatar?: string
  /** Stores already cleared in this run; they get a tick. */
  cleared?: Set<string>
  /** Store node ids that are options for the trip being built; they get a blue ring. */
  picked?: Set<string>
  /** The store whose card is open, and the card itself (drawn next to the store). */
  selected?: string
  card?: ReactNode
  onStoreClick?: (store: StoreInfo) => void
  /** Called with the floor a tapped escalator or elevator goes to. */
  onLiftClick?: (toFloor: number) => void
}

const WIDTH = 1000, HEIGHT = 520, MARGIN = 75
const BLOCK_H = 62

/** An axis-aligned box: left, top, right, bottom. Used to keep labels off the things already drawn. */
type Box = [number, number, number, number]
const around = (x: number, y: number, halfW: number, halfH: number): Box => [x - halfW, y - halfH, x + halfW, y + halfH]
const overlaps = (a: Box, b: Box) => a[0] < b[2] && b[0] < a[2] && a[1] < b[3] && b[1] < a[3]
/** Where a label sits next to its symbol. The last four hang below or above it and run off to one side. */
type Side = 'right' | 'left' | 'below' | 'above' | 'below-left' | 'below-right' | 'above-left' | 'above-right'
const SIDES: Side[] = ['right', 'left', 'below', 'above', 'below-left', 'below-right', 'above-left', 'above-right']
const SYMBOL = 17 // half the width of a lift symbol

/**
 * Draws one floor as SVG. Coordinates come straight from nodes.csv (we drew them ourselves), so no map
 * library is needed. The route is split into runs of consecutive nodes on this floor; a run that leaves
 * the floor ends at an escalator or elevator, and that lift's label then says where to go.
 */
export function FloorMap({ map, floor, path, stops, lines, activeNodes, avatar, cleared, picked, selected, card, onStoreClick, onLiftClick }: Props) {
  const byId = new Map(map.nodes.map((n) => [n.id, n]))
  const onFloor = (id: string) => byId.get(id)?.floor === floor
  const storeAt = new Map(map.stores.map((s) => [s.nodeId, s]))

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

  // Where the route changes floor: the lift you step onto says "go up/down", the one you step off says "arrive".
  const transfers = new Map<string, string>()
  const transferFloor = new Map<string, number>()
  for (let i = 0; i + 1 < path.length; i++) {
    const a = byId.get(path[i])!, b = byId.get(path[i + 1])!
    if (a.floor === b.floor) continue
    transfers.set(a.id, `Go ${b.floor > a.floor ? 'up' : 'down'} to Level ${b.floor}`)
    transferFloor.set(a.id, b.floor)
    if (!transfers.has(b.id)) {
      transfers.set(b.id, `Arrive from Level ${a.floor}`)
      transferFloor.set(b.id, a.floor)
    }
  }

  const nodes = map.nodes.filter((n) => n.floor === floor)
  // A small floor (Level 3) is cropped top and bottom, at the same scale, so it does not leave a blank card.
  const top = Math.max(0, Math.min(...nodes.map((n) => n.y)) - MARGIN)
  const bottom = Math.min(HEIGHT, Math.max(...nodes.map((n) => n.y)) + MARGIN)
  const edges = map.edges.filter((e) => onFloor(e.from) && onFloor(e.to))
  const isHall = (n: MapNode) => n.type === 'CORRIDOR' || n.type === 'ENTRANCE'
  const stores = nodes.filter((n) => n.type === 'STORE')
  const lifts = nodes.filter((n) => n.type === 'ESCALATOR' || n.type === 'ELEVATOR')
  const entrances = nodes.filter((n) => n.type === 'ENTRANCE')
  const landmarks = nodes.filter((n) => n.type === 'LANDMARK')
  const stopLabel = new Map(stops.map((s) => [s.nodeId, s.label]))
  const start = path[0], end = path[path.length - 1]
  const hasRoute = path.length > 0

  /** The node a store, lift or entrance hangs off (its door onto the walkway). */
  const doorOf = (n: MapNode) => {
    const e = edges.find((x) => x.from === n.id || x.to === n.id)
    return e ? byId.get(e.from === n.id ? e.to : e.from)! : n
  }
  /** Floors you can ride to from this lift. An escalator that only arrives here has none. */
  const ridesTo = (n: MapNode) => map.edges.flatMap((e) => {
    const other = e.from === n.id ? e.to : e.bidirectional && e.to === n.id ? e.from : null
    const floorThere = other === null ? floor : byId.get(other)!.floor
    return floorThere === floor ? [] : [floorThere]
  })

  // Everything a label must not sit on: shop blocks, lift and entrance symbols, landmark boxes and walkways.
  const taken: Box[] = [
    ...stores.map((n) => around(n.x, n.y, blockWidth(storeAt.get(n.id)?.name ?? '') / 2, BLOCK_H / 2)),
    ...lifts.map((n) => around(n.x, n.y, 17, 17)),
    ...entrances.map((n) => around(n.x, n.y, 12, 12)),
    ...landmarks.map((n) => around(n.x, n.y, landmarkWidth(n) / 2, 20)),
    ...edges.map((e): Box => {
      const a = byId.get(e.from)!, b = byId.get(e.to)!
      const half = isHall(a) && isHall(b) ? 22 : 12
      return [Math.min(a.x, b.x) - half, Math.min(a.y, b.y) - half, Math.max(a.x, b.x) + half, Math.max(a.y, b.y) + half]
    }),
  ]
  /** First side of the node where a w-by-h label fits on the canvas without covering anything. */
  const freeSide = (n: MapNode, w: number, h: number, gap: number, order: Side[]): Side => {
    const boxFor: Record<Side, Box> = {
      right: [n.x + gap, n.y - h / 2, n.x + gap + w, n.y + h / 2],
      left: [n.x - gap - w, n.y - h / 2, n.x - gap, n.y + h / 2],
      below: [n.x - w / 2, n.y + gap, n.x + w / 2, n.y + gap + h],
      above: [n.x - w / 2, n.y - gap - h, n.x + w / 2, n.y - gap],
      'below-left': [n.x + SYMBOL - w, n.y + gap, n.x + SYMBOL, n.y + gap + h],
      'below-right': [n.x - SYMBOL, n.y + gap, n.x - SYMBOL + w, n.y + gap + h],
      'above-left': [n.x + SYMBOL - w, n.y - gap - h, n.x + SYMBOL, n.y - gap],
      'above-right': [n.x - SYMBOL, n.y - gap - h, n.x - SYMBOL + w, n.y - gap],
    }
    const fits = (b: Box) => b[0] >= 6 && b[2] <= WIDTH - 6 && b[1] >= top + 8 && b[3] <= bottom - 6
      && !taken.some((t) => overlaps(b, t))
    // If no side is completely free, take the one that covers the least instead of always the first.
    const covered = (b: Box) => (b[0] < 6 || b[2] > WIDTH - 6 || b[1] < top + 8 || b[3] > bottom - 6 ? 1e6 : 0)
      + taken.reduce((sum, t) => sum + Math.max(0, Math.min(b[2], t[2]) - Math.max(b[0], t[0])) * Math.max(0, Math.min(b[3], t[3]) - Math.max(b[1], t[1])), 0)
    const side = order.find((s) => fits(boxFor[s]))
      ?? order.reduce((best, s) => (covered(boxFor[s]) < covered(boxFor[best]) ? s : best))
    taken.push(boxFor[side])
    return side
  }

  // With a walk-through running, the whole route stays visible but pale, and the current stretch is drawn on top.
  const active = (activeNodes ?? []).filter(onFloor).map((id) => byId.get(id)!)
  const guided = activeNodes !== undefined
  const route = runs.map((run, i) => {
    const points = run.map((n) => `${n.x},${n.y}`).join(' ')
    return (
      <g key={i} className={guided ? 'route-rest' : ''}>
        <polyline points={points} className="route" />
        {!guided && <polyline points={points} className="route-flow" />}
      </g>
    )
  })
  const activePoints = active.map((n) => `${n.x},${n.y}`).join(' ')
  const activeRoute = active.length > 1 && (
    // The key restarts the draw-in animation whenever the stretch changes.
    <g key={activePoints}>
      <polyline points={activePoints} className="route route-draw" pathLength={1} />
      <polyline points={activePoints} className="route-flow" />
    </g>
  )

  const height = bottom - top + 40
  const selectedNode = selected ? nodes.find((n) => n.id === selected) : undefined

  return (
    <div className="floor-wrap">
    <svg viewBox={`0 ${top - 40} ${WIDTH} ${height}`} className="floor" role="img" aria-label={`Map of level ${floor}`}>
      <text x={16} y={top - 12} className="floor-label">Level {floor}</text>
      <text x={WIDTH - 16} y={top - 14} className="compass">← North</text>

      <rect x={4} y={top + 4} width={WIDTH - 8} height={bottom - top - 8} rx={26} className="plate" />

      {/* Walkways: first the outline, then the surface on top, so crossings join cleanly. */}
      {['edge', 'fill'].map((layer) => edges.map((e) => {
        const a = byId.get(e.from)!, b = byId.get(e.to)!
        const hall = isHall(a) && isHall(b)
        return (
          <line key={layer + e.from + e.to} x1={a.x} y1={a.y} x2={b.x} y2={b.y}
            className={`walk walk-${layer} ${hall ? 'hall' : 'door'} ${hasRoute ? 'has-route' : ''}`} />
        )
      }))}

      {landmarks.map((n) => (
        <g key={n.id} className="landmark">
          <rect x={n.x - landmarkWidth(n) / 2} y={n.y - 20} width={landmarkWidth(n)} height={40} rx={10} />
          <text x={n.x} y={n.y + 5.5}>{landmarkName(n.id)}</text>
        </g>
      ))}

      {route}
      {activeRoute}

      {stores.map((n) => {
        const store = storeAt.get(n.id)
        if (!store) return null
        const props = {
          node: n, store, line: lines?.get(n.id), stop: stopLabel.get(n.id),
          here: hasRoute && n.id === start && !stopLabel.has(n.id),
          cleared: cleared?.has(n.id) ?? false,
          dim: hasRoute && !stopLabel.has(n.id) && n.id !== start && !cleared?.has(n.id),
          // The label and the line pill go on the side facing away from the door (below, when the door is at the side).
          outward: (doorOf(n).y > n.y ? -1 : 1) as 1 | -1,
          picked: picked?.has(n.id) ?? false,
          open: n.id === selected,
          onClick: onStoreClick && (() => onStoreClick(store)),
        }
        return <StoreBlock key={n.id} {...props} />
      })}

      {/* Lifts on the route are placed first, so their longer labels get the free spots. */}
      {[...lifts].sort((x, y) => Number(transfers.has(y.id)) - Number(transfers.has(x.id))).map((n) => {
        const escalator = n.type === 'ESCALATOR'
        const to = ridesTo(n)
        const name = transfers.get(n.id) ?? (escalator ? 'Escalator' : 'Elevator')
        const note = transfers.has(n.id) ? `by ${escalator ? 'escalator' : 'elevator'}`
          : to.length ? `to Level ${to.join(' and ')}` : 'arrivals only'
        const w = Math.max(name.length * 7.8, note.length * 6.8)
        const side = freeSide(n, w, 34, 23, SIDES)
        const goesTo = transferFloor.get(n.id) ?? to[0]
        return <Lift key={n.id} node={n} escalator={escalator} name={name} note={note} side={side} used={transfers.has(n.id)}
          onClick={onLiftClick && goesTo !== undefined ? () => onLiftClick(goesTo) : undefined} />
      })}

      {entrances.map((n) => {
        const role = !hasRoute ? null : n.id === start && n.id === end ? 'start and exit' : n.id === start ? 'start' : n.id === end ? 'exit' : null
        const label = entranceName(n.id) + (role ? ` · ${role}` : '')
        const door = doorOf(n)
        const away: Side = door.y < n.y ? 'below' : door.y > n.y ? 'above' : door.x < n.x ? 'right' : 'left'
        const side = freeSide(n, label.length * 7.9, 18, 17, [away, 'above', 'below', 'right', 'left'])
        return (
          <g key={n.id} className={`entrance ${role ? 'entrance-used' : ''}`}>
            <circle cx={n.x} cy={n.y} r={12} className="entrance-dot" />
            <SideLabel node={n} side={side} gap={17} lines={[{ text: label, className: 'entrance-name' }]} />
          </g>
        )
      })}

      {/* Drawn last so the player's piece is never hidden behind a store. */}
      {avatar && active.length > 0 && (
        <Walker key={`walker ${activePoints}`} points={active} avatar={avatar}
          stopShort={active[active.length - 1].type === 'STORE' ? BLOCK_H / 2 + 24 : 0} />
      )}
    </svg>
    {selectedNode && card && (
      // The card hangs below a store in the top half of the picture and above one in the bottom half.
      <div className={`store-card ${selectedNode.y - top > (bottom - top) / 2 ? 'above' : 'below'} ${selectedNode.x < 230 ? 'at-left' : selectedNode.x > 770 ? 'at-right' : ''}`}
        style={{ left: `${selectedNode.x / WIDTH * 100}%`, top: `${(selectedNode.y - (top - 40)) / height * 100}%` }}>
        {card}
      </div>
    )}
    </div>
  )
}

/** Explains the colours and symbols once, under the floors. */
export function MapLegend() {
  return (
    <ul className="legend" aria-label="Map legend">
      <li><span className="key key-route" />Your route</li>
      <li><span className="pill-key line-none">No line</span></li>
      <li><span className="pill-key line-some">10-20 min</span></li>
      <li><span className="pill-key line-long">30+ min</span></li>
      <li><svg viewBox="-17 -17 34 34" className="key-svg"><LiftSymbol escalator /></svg>Escalator</li>
      <li><svg viewBox="-17 -17 34 34" className="key-svg"><LiftSymbol escalator={false} /></svg>Elevator</li>
      <li><span className="key key-entrance" />Entrance</li>
    </ul>
  )
}

/** Green = no line, amber = 10-20 min, red = 30+. Dashed outline = demo data. No colour = nobody reported. */
export function lineClass(line?: StoreStatus): string {
  if (!line || line.source === 'UNKNOWN' || line.waitMin === null) return 'line-unknown'
  const level = line.waitMin === 0 ? 'line-none' : line.waitMin < 30 ? 'line-some' : 'line-long'
  return line.source === 'DEMO' ? `${level} line-demo` : level
}

function lineText(line: StoreStatus): string {
  if (line.waitMin === 0) return 'No line'
  return line.waitMin! >= 30 ? '30+ min' : `~${line.waitMin} min`
}

/** A shop block is as wide as its longest line of text needs, so the corner badges never cover the name. */
function blockWidth(name: string): number {
  return Math.max(150, Math.max(...splitName(name).map((part) => part.length)) * 9 + 44)
}

function landmarkWidth(n: MapNode): number {
  return landmarkName(n.id).length * 8.6 + 24
}

/** "The Cheesecake Factory" does not fit on one line of a block: break at the space nearest the middle. */
function splitName(name: string): string[] {
  if (name.length <= 14) return [name]
  const mid = name.length / 2
  let best = -1
  for (let i = name.indexOf(' '); i !== -1; i = name.indexOf(' ', i + 1)) {
    if (best === -1 || Math.abs(i - mid) < Math.abs(best - mid)) best = i
  }
  return best === -1 ? [name] : [name.slice(0, best), name.slice(best + 1)]
}

interface StoreProps {
  node: MapNode; store: StoreInfo; line?: StoreStatus
  /** Stop number when this store is on the route. */
  stop?: string
  /** You are standing here (replanning from this store). */
  here: boolean
  /** Already cleared in this run. */
  cleared: boolean
  dim: boolean
  /** 1 when the side away from the door is below the store, -1 when it is above. */
  outward: 1 | -1
  picked: boolean
  /** Its card is open. */
  open: boolean
  onClick?: () => void
}

/** Makes an SVG group behave like a button for mouse, touch and keyboard. */
function pressable(onClick: (() => void) | undefined, label: string) {
  if (!onClick) return {}
  return {
    role: 'button', tabIndex: 0, 'aria-label': label, onClick,
    onKeyDown: (e: KeyboardEvent) => { if (e.key === 'Enter' || e.key === ' ') { e.preventDefault(); onClick() } },
  }
}

/** A live line as a coloured pill with words, so it does not rely on colour alone. */
function LinePill({ x, y, line }: { x: number; y: number; line?: StoreStatus }) {
  const cls = lineClass(line)
  if (cls === 'line-unknown') return null
  return (
    <g>
      <rect x={x - 38} y={y - 12} width={76} height={24} rx={12} className={`pill ${cls}`} />
      <text x={x} y={y + 5} className="pill-text">{lineText(line!)}</text>
    </g>
  )
}

function StoreBlock({ node, store, line, stop, here, cleared, dim, outward, picked, open, onClick }: StoreProps) {
  const cat = categoryLook(store.category)
  const name = splitName(store.name)
  const BLOCK_W = blockWidth(store.name)
  const left = node.x - BLOCK_W / 2, top = node.y - BLOCK_H / 2
  return (
    <g className={`block ${stop ? 'on-route' : ''} ${cleared ? 'cleared' : ''} ${picked ? 'picked' : ''} ${open ? 'open' : ''} ${onClick ? 'pressable' : ''}`}
      {...pressable(onClick, `${store.name}, ${cat.label}, level ${store.floor}`)}>
      <g className={dim && !open ? 'dim' : ''}>
        {/* A darker slab under the block makes it read as a little building. */}
        <rect x={left} y={top + 7} width={BLOCK_W} height={BLOCK_H} rx={12} fill={cat.color} className="block-base" />
        <rect x={left} y={top} width={BLOCK_W} height={BLOCK_H} rx={12} fill={cat.tint} stroke={cat.color} className="block-box" />
        {name.map((part, i) => (
          <text key={part} x={node.x} y={node.y + 6 + (i - (name.length - 1) / 2) * 19} className="block-name">{part}</text>
        ))}
        <circle cx={left + 5} cy={top + 5} r={15} stroke={cat.color} className="cat-badge" />
        <text x={left + 5} y={top + 11} className="cat-icon">{cat.icon}</text>
      </g>
      {stop && (
        <g>
          <polygon points={starPoints(left + BLOCK_W - 5, top + 3, 23, 11.5)} className="stop" />
          <text x={left + BLOCK_W - 5} y={top + 9.5} className="stop-num">{stop}</text>
        </g>
      )}
      {cleared && (
        <g>
          <circle cx={left + BLOCK_W - 5} cy={top + 5} r={15} className="cleared-badge" />
          <path d={`M${left + BLOCK_W - 12},${top + 5} l5,5 l9,-10`} className="cleared-tick" />
        </g>
      )}
      {here && (
        <g>
          <rect x={left + BLOCK_W - 34} y={top - 8} width={48} height={24} rx={12} className="here" />
          <text x={left + BLOCK_W - 10} y={top + 9} className="here-text">You</text>
        </g>
      )}
      <LinePill x={node.x} y={node.y + outward * (BLOCK_H / 2 + 5)} line={line} />
    </g>
  )
}

/** Corner points of a five-pointed star, for the stage badge. */
function starPoints(cx: number, cy: number, outer: number, inner: number): string {
  return Array.from({ length: 10 }, (_, i) => {
    const r = i % 2 === 0 ? outer : inner
    const a = -Math.PI / 2 + (i * Math.PI) / 5
    return `${(cx + r * Math.cos(a)).toFixed(1)},${(cy + r * Math.sin(a)).toFixed(1)}`
  }).join(' ')
}

/**
 * The player's piece. It walks the stretch once and then waits at the end of it, so the picture shows
 * where the next escalator or store is. `stopShort` is how far before the last point it stops. Moved with requestAnimationFrame because SVG's own animateMotion
 * starts counting from page load, not from when the element appears.
 */
function Walker({ points, avatar, stopShort }: { points: MapNode[]; avatar: string; stopShort: number }) {
  const ref = useRef<SVGGElement>(null)
  const stretch = points.map((n) => n.id).join(' ') // the array is rebuilt on every render, so depend on its content
  useEffect(() => {
    const el = ref.current
    if (!el) return
    const lengths = points.slice(1).map((n, i) => Math.hypot(n.x - points[i].x, n.y - points[i].y))
    // At a store the piece waits at the door, so it does not cover the store's name.
    if (lengths.length) lengths[lengths.length - 1] = Math.max(0, lengths[lengths.length - 1] - stopShort)
    const total = lengths.reduce((a, b) => a + b, 0)
    const place = (t: number) => {
      let left = t * total, i = 0
      while (i < lengths.length - 1 && left > lengths[i]) left -= lengths[i++]
      const a = points[i], b = points[i + 1] ?? a
      const whole = Math.hypot(b.x - a.x, b.y - a.y)
      const f = whole ? Math.min(1, left / whole) : 0
      el.setAttribute('transform', `translate(${a.x + (b.x - a.x) * f} ${a.y + (b.y - a.y) * f})`)
    }
    const still = window.matchMedia('(prefers-reduced-motion: reduce)').matches
    // On a phone the map scrolls sideways: bring the end of this stretch into view. Never moves the page up or down.
    const scroller = el.closest('.maps-scroll')
    const svg = el.ownerSVGElement
    if (scroller && svg && scroller.scrollWidth > scroller.clientWidth) {
      const end = points[points.length - 1]
      const x = (end.x / WIDTH) * svg.getBoundingClientRect().width
      scroller.scrollTo({ left: x - scroller.clientWidth / 2, behavior: still ? 'auto' : 'smooth' })
    }
    if (total === 0 || still) { place(1); return }
    const duration = Math.min(2600, Math.max(900, total * 4.5))
    const t0 = performance.now()
    let frame = requestAnimationFrame(function tick(now) {
      const t = Math.min(1, (now - t0) / duration)
      place(t < 0.5 ? 2 * t * t : 1 - (2 - 2 * t) ** 2 / 2) // ease in and out
      if (t < 1) frame = requestAnimationFrame(tick)
    })
    return () => cancelAnimationFrame(frame)
    // eslint-disable-next-line react-hooks/exhaustive-deps
  }, [stretch])
  return (
    <g ref={ref} className="walker" transform={`translate(${points[0].x} ${points[0].y})`}>
      <g className="walker-bob">
        <ellipse cy={20} rx={13} ry={4} className="walker-shadow" />
        <circle r={19} className="walker-disc" />
        <text y={8} className="walker-face">{avatar}</text>
      </g>
    </g>
  )
}

/** One or two lines of text next to a symbol, on the given side. */
function SideLabel({ node, side, gap, lines }: { node: MapNode; side: Side; gap: number; lines: { text: string; className: string }[] }) {
  const height = lines.length * 17
  const toLeft = side === 'left' || side.endsWith('-left'), toRight = side === 'right' || side.endsWith('-right')
  const x = side === 'right' ? node.x + gap : side === 'left' ? node.x - gap
    : toLeft ? node.x + SYMBOL : toRight ? node.x - SYMBOL : node.x
  const top = side.startsWith('below') ? node.y + gap : side.startsWith('above') ? node.y - gap - height : node.y - height / 2
  return (
    <g textAnchor={toRight ? 'start' : toLeft ? 'end' : 'middle'}>
      {lines.map((l, i) => <text key={l.text} x={x} y={top + 13 + i * 17} className={l.className}>{l.text}</text>)}
    </g>
  )
}

/** Drawn, not typed, so it looks the same whatever fonts the device has. */
function LiftSymbol({ escalator }: { escalator: boolean }) {
  return (
    <>
      <rect x={-17} y={-17} width={34} height={34} rx={9} className="lift-box" />
      {escalator
        ? <polyline points="-10,8 -4,8 -4,2 2,2 2,-4 10,-4" className="lift-steps" />
        : <path d="M0,-10 L6,-2 L-6,-2 Z M0,10 L6,2 L-6,2 Z" className="lift-arrows" />}
    </>
  )
}

function Lift({ node, escalator, name, note, side, used, onClick }: {
  node: MapNode; escalator: boolean; name: string; note: string; side: Side; used: boolean; onClick?: () => void
}) {
  return (
    <g className={`lift ${used ? 'lift-used' : ''} ${onClick ? 'pressable' : ''}`} {...pressable(onClick, `${name}, ${note}`)}>
      {used && <rect x={node.x - 22} y={node.y - 22} width={44} height={44} rx={13} className="lift-halo" />}
      <g transform={`translate(${node.x} ${node.y})`}><LiftSymbol escalator={escalator} /></g>
      <SideLabel node={node} side={side} gap={23} lines={[{ text: name, className: 'lift-name' }, { text: note, className: 'lift-note' }]} />
    </g>
  )
}
