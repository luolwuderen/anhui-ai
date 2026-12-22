import request from './request'

export interface AllocProject {
  taskId: number
  taskName?: string
  auditTier?: string
  dataSource?: string
  projectId: number
  projectCode?: string
  projectName?: string
  regionCode?: string
  regionName?: string
  unit?: string
  batch?: string
  applyAmount?: number | string
  assigneeId?: number
  assigneeName?: string
  assignType?: string
  assignedAt?: string
  runId?: number
  runProjectId?: number
  runStatus?: string
  reviewStatus?: string
  flowStatus?: string
  flowNode?: string
  flowRemark?: string
  flowRunProjectId?: number
  reportedAt?: string
  returnedAt?: string
  finishedAt?: string
  returnTarget?: string
  sourceReportedAt?: string
  errorMessage?: string
}

export interface AllocPage {
  records: AllocProject[]
  total: number
  pendingTotal: number
  assignedTotal: number
}

export interface ReviewerCandidate {
  userId: number
  username: string
  realName: string
  deptName?: string
  regionCodes?: string
  regionNames?: string
  activeCount?: number
}

export interface FlowLog {
  id: number
  taskId: number
  projectId: number
  taskName?: string
  auditTier?: string
  action: string
  fromTier?: string
  toTier?: string
  fromAssigneeId?: number
  fromAssigneeName?: string
  toAssigneeId?: number
  toAssigneeName?: string
  regionCode?: string
  regionName?: string
  comment?: string
  operatorId?: number
  operatorName?: string
  createTime: string
}

export interface ReviewerRegion {
  regionCode: string
  regionName?: string
  reviewerTier: string
}

export interface AllocQuery {
  tab: 'pending' | 'assigned'
  projectName?: string
  projectCode?: string
  region?: string
  status?: string
  taskId?: number
  pageNum: number
  pageSize: number
}

export interface AssignItem {
  taskId: number
  projectId: number
}

export function fetchAllocPage(params: AllocQuery) {
  return request.get('/alloc/page', { params }) as Promise<AllocPage>
}

export function fetchReviewers(params: {
  taskId?: number
  projectId?: number
  regionCode?: string
  tier?: string
}) {
  return request.get('/alloc/reviewers', { params }) as Promise<ReviewerCandidate[]>
}

export function assignProjects(data: {
  items: AssignItem[]
  assigneeId: number
  assignType?: 'SINGLE' | 'REGION'
  comment?: string
}) {
  return request.post('/alloc/assign', data) as Promise<number>
}

export function reassignProjects(data: {
  items: AssignItem[]
  assigneeId: number
  assignType?: 'SINGLE' | 'REGION'
  comment?: string
}) {
  return request.post('/alloc/reassign', data) as Promise<number>
}

export interface FlowActionPayload {
  taskId: number
  projectId: number
  comment?: string
}

export function reportToProvince(data: FlowActionPayload) {
  return request.post('/alloc/flow/report-province', data) as Promise<unknown>
}

export function completeProvinceReview(data: FlowActionPayload) {
  return request.post('/alloc/flow/complete-province', data) as Promise<unknown>
}

export function returnProject(data: FlowActionPayload) {
  return request.post('/alloc/flow/return', data) as Promise<unknown>
}

export function fetchFlowLogs(taskId: number, projectId: number) {
  return request.get('/alloc/flow-logs', { params: { taskId, projectId } }) as Promise<FlowLog[]>
}

export function fetchReviewerRegions(userId: number) {
  return request.get(`/users/${userId}/review-regions`) as Promise<ReviewerRegion[]>
}

export function saveReviewerRegions(
  userId: number,
  regions: Array<{ regionCode: string; reviewerTier: string }>
) {
  return request.put(`/users/${userId}/review-regions`, { regions }) as Promise<void>
}
