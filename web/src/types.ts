// Shapes returned by the Spring Boot API. Kept in one file so a backend change shows up as a type error here.

export type NodeType = 'STORE' | 'ESCALATOR' | 'ELEVATOR' | 'ENTRANCE' | 'CORRIDOR' | 'LANDMARK'

export interface MapNode { id: string; floor: number; x: number; y: number; type: NodeType }
export interface MapEdge { from: string; to: string; walkSeconds: number; bidirectional: boolean }
export interface StoreInfo {
  id: string; name: string; category: string; floor: number; nodeId: string
  open: string; close: string; defaultDwellMin: number
}
export interface MallMap { mall: string; hoursDate: string; nodes: MapNode[]; edges: MapEdge[]; stores: StoreInfo[] }

export interface RouteLeg { from: string; to: string; seconds: number; path: string[] }
export interface RouteResponse { legs: RouteLeg[]; totalSeconds: number }

export type PlanMode = 'PLAN_AHEAD' | 'LIVE'
export type QueueSource = 'REPORT' | 'DEMO' | 'UNKNOWN'

export interface NeedInput { group: string; candidates: string[]; dwellMin: number | null }
export interface PlanRequest {
  startNode: string; endNode: string; startTime: string; deadline: string
  needs: NeedInput[]; order: string[][]; completed: string[]
  mode: PlanMode; conservative: boolean
}

export interface PlanStop {
  group: string; storeId: string; storeName: string; walkMin: number; arrive: string
  waitOpenMin: number; queueMin: number; queueSource: QueueSource; reportAgeMin: number | null
  dwellMin: number; leave: string; path: string[]
}
export interface PlanResponse {
  status: 'OK' | 'LATE' | 'INFEASIBLE_HOURS'
  stops: PlanStop[]; exitPath: string[]; arriveExit: string | null
  slackMin: number | null; lateMin: number | null; floorChanges: number
  assumptions: string[]; routesTried: number
}

export interface StoreStatus { storeId: string; waitMin: number | null; source: QueueSource; ageMin: number | null }
export interface MallStatus { serverTime: string; stores: StoreStatus[] }
export interface ReportResponse { reportId: number; status: string; duplicate: boolean }

export interface ParseResponse {
  type: 'REQUEST' | 'FOLLOW_UP' | 'UNSUPPORTED'
  request: PlanRequest | null; question: string | null; message: string | null
}
