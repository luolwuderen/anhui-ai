import request from './request'

export interface HomeRun {
  runId: number
  taskId: number
  taskName: string
  roundNo?: number
  status: string
  totalCount?: number
  passCount?: number
  failCount?: number
  insufficientCount?: number
  startTime?: string
  endTime?: string
}

export interface HomeOverview {
  pendingProjectCount: number
  totalProjectCount: number
  includedProjectCount: number
  coverageRate: number
  unIncludedCount: number
  pendingReviewCount: number
  doingReviewCount: number
  weekNewPendingCount: number
  weekNewBatches: string
  recentRuns: HomeRun[]
}

export interface HomePendingProject {
  projectCode: string
  projectName: string
  region?: string
  unit?: string
  batch?: string
  applyAmount?: number
  createTime?: string
}

export interface HomeBatchStat {
  batch: string
  totalCount: number
  reviewedCount: number
  pendingCount: number
}

export interface HomeTaskCoverage {
  taskId: number
  taskName: string
  publishStatus: string
  projectCount: number
  execRound?: string
  rangeLabel: string
}

export function fetchHomeOverview() {
  return request.get('/home/overview') as Promise<HomeOverview>
}

export function fetchHomePendingProjects() {
  return request.get('/home/pending-projects') as Promise<HomePendingProject[]>
}

export function fetchHomeBatchStats() {
  return request.get('/home/batch-stats') as Promise<HomeBatchStat[]>
}

export function fetchHomeTaskCoverage() {
  return request.get('/home/task-coverage') as Promise<HomeTaskCoverage[]>
}

export interface WorkbenchBar {
  label: string
  num: number
  extra: number
}

export interface WorkbenchKV {
  name: string
  num: number
  percent: number
  note?: string
}

export interface WorkbenchMetric {
  name: string
  value: string
  percent: number
  tone: string
  hint?: string
}

export interface WorkbenchService {
  name: string
  detail: string
  status: string
}

export interface WorkbenchEvent {
  timeLabel: string
  operator: string
  module: string
  content: string
  result?: string
  level?: string
}

export interface WorkbenchTodo {
  title: string
  hint: string
  path: string
  tone: string
  count: number
}

export interface SystemWorkbench {
  totalUsers: number
  enabledUsers: number
  pendingGrantUsers: number
  disabledUsers: number
  frozenUsers: number
  protectedUsers: number
  totalDepts: number
  activeDepts: number
  passwordExpiredUsers: number
  lockedUsers: number
  todayLoginCount: number
  todayAuditCount: number
  weeklyEvents: WorkbenchBar[]
  services: WorkbenchService[]
  resources: WorkbenchMetric[]
  todos: WorkbenchTodo[]
  recentEvents: WorkbenchEvent[]
}

export interface SecurityWorkbench {
  totalUsers: number
  pendingGrantUsers: number
  grantCompletionRate: number
  roleCount: number
  enabledRoleCount: number
  monthGrantCount: number
  weekGrantCount: number
  failedLogin24h: number
  lockedUsers: number
  deniedGrant24h: number
  successLogin7d: number
  failedLogin7d: number
  weeklyGrants: WorkbenchBar[]
  loginTrend: WorkbenchBar[]
  roleDistribution: WorkbenchKV[]
  scopeDistribution: WorkbenchKV[]
  todos: WorkbenchTodo[]
  recentGrants: WorkbenchEvent[]
}

export interface AuditWorkbench {
  todayLogCount: number
  todaySuccessCount: number
  todayFailCount: number
  todayLoginCount: number
  todayFailedLoginCount: number
  todayModuleCount: number
  todayExportCount: number
  weeklyLogs: WorkbenchBar[]
  moduleStats: WorkbenchKV[]
  resultStats: WorkbenchKV[]
  operatorTop: WorkbenchKV[]
  todos: WorkbenchTodo[]
  recentEvents: WorkbenchEvent[]
}

export interface WorkbenchReport {
  type: string
  title: string
  rangeLabel: string
  generatedAt: string
  html: string
}

export function fetchSystemWorkbench() {
  return request.get('/home/workbench/system') as Promise<SystemWorkbench>
}

export function fetchSecurityWorkbench() {
  return request.get('/home/workbench/security') as Promise<SecurityWorkbench>
}

export function fetchAuditWorkbench() {
  return request.get('/home/workbench/audit') as Promise<AuditWorkbench>
}

export function fetchWorkbenchReport(type: 'system' | 'security' | 'audit') {
  return request.get('/home/workbench/summary', { params: { type } }) as Promise<WorkbenchReport>
}
