import request from './request'

export interface WorkflowNode {
  id: string
  type: string
  name: string
  config?: Record<string, any>
  x?: number
  y?: number
  failStrategy?: string
}

export interface WorkflowEdge {
  from: string
  to: string
  condition?: string
  label?: string
  mapping?: Record<string, string>
}

export interface WorkflowDefinition {
  name?: string
  description?: string
  failStrategy?: string
  nodes: WorkflowNode[]
  edges: WorkflowEdge[]
}

export interface WorkflowItem {
  id: number
  name: string
  description?: string | null
  status: string
  version: string
  pipelineMode?: string
  engineType?: 'LOCAL' | 'DIFY' | string
  difyAppId?: string | null
  difyEmbedUrl?: string | null
  difyReady?: boolean | null
  /** 任务可选流程接口返回：绑定的 Dify 应用已在「工作流应用」侧删除 */
  stale?: boolean | null
  versionNo?: number
  publishedBy?: string | null
  publishedAt?: string | null
  failStrategy?: string
  nodeCount: number
  edgeCount: number
  updatedBy?: string | null
  updateTime?: string | null
  lastRunTime?: string | null
  runCount?: number
  definition?: WorkflowDefinition
  steps?: WorkflowStep[]
}

/** 有序步骤：节点编码、顺序、启用条件、失败策略、配置与画布坐标 */
export interface WorkflowStep {
  id?: number
  nodeCode: string
  nodeName?: string
  stepOrder?: number
  enabledWhen?: string | null
  policy?: string | null
  config?: Record<string, any>
  layoutX?: number | null
  layoutY?: number | null
}

/** 步骤编排节点目录项 */
export interface WorkflowNodeSpec {
  code: string
  name: string
  description?: string
  defaultPolicy?: string
  consumes: string[]
  produces: string[]
  policies: string[]
  conditionExamples: string[]
}

export interface WorkflowStepValidation {
  valid: boolean
  errors: string[]
  warnings: string[]
}

export interface WorkflowStepDetail {
  workflowId: number
  pipelineMode: string
  steps: WorkflowStep[]
  validation: WorkflowStepValidation
  conversionWarnings: string[]
}

export interface WorkflowVersion {
  id: number
  versionNo: number
  operator?: string | null
  remark?: string | null
  createTime?: string | null
  current: boolean
}

/** 运行内单个步骤的执行轨迹 */
export interface WorkflowNodeLog {
  id: number
  runId: number
  traceId?: string
  nodeCode: string
  nodeName?: string
  stepOrder: number
  status: string
  inputSummary?: string | null
  outputSummary?: string | null
  errorMessage?: string | null
  durationMs?: number | null
  startTime?: string | null
}

export interface WorkflowIssue {
  code: string
  message: string
  nodeId?: string | null
  level: string
}

export interface WorkflowValidation {
  valid: boolean
  nodeCount: number
  edgeCount: number
  topologicalOrder: string[]
  issues: WorkflowIssue[]
}

export interface NodeTraceLog {
  epochMs: number
  level: string
  message: string
}

export interface NodeTrace {
  nodeId: string
  nodeType?: string
  nodeName?: string
  status: string
  error?: string | null
  attempts: number
  startEpochMs: number
  durationMs: number
  input: Record<string, any>
  output: Record<string, any>
  logs?: NodeTraceLog[]
}

export interface WorkflowRun {
  id: number
  runNo: string
  workflowId: number
  workflowName?: string
  workflowVersion?: string
  status: string
  triggerType?: string
  operator?: string
  nodeCount?: number
  durationMs?: number | null
  input: Record<string, any>
  output: Record<string, any>
  error?: string | null
  trace: NodeTrace[]
  paused?: boolean
  pendingNodeId?: string
  startTime?: string | null
  endTime?: string | null
  createTime?: string | null
}

export interface WorkflowSaveRequest {
  id?: number
  name: string
  description?: string
  failStrategy?: string
  nodes: WorkflowNode[]
  edges: WorkflowEdge[]
  changeNote?: string
}

export interface WorkflowDebugNodeRequest {
  nodeId: string
  input: Record<string, any>
}

export interface WorkflowDebugNodeResult {
  trace: NodeTrace
  output: Record<string, any>
  routedEdges: string[]
}

export interface WorkflowDebugRunRequest {
  input?: Record<string, any>
  breakpoints?: string[]
}

export function fetchWorkflows() {
  return request.get('/workflows') as Promise<WorkflowItem[]>
}

/** 任务可选执行流程：已接入的流程 + 尚未接入的工作流应用 */
export interface WorkflowBindable {
  workflows: WorkflowItem[]
  unboundApps: WorkflowDifyApp[]
}

/**
 * 任务配置可选执行流程：与「工作流应用」页面同源，含已接入的 Dify 流程与尚未接入的应用；
 * includeId 用于编辑任务时回显已绑定但应用已删除的流程。
 */
export function fetchWorkflowExecutionOptions(includeId?: number) {
  return request.get('/workflows/bindable', { params: includeId ? { includeId } : {} }) as Promise<WorkflowBindable>
}

/** 把工作流应用页面创建的应用接入本地流程台账，返回对应的本地流程 */
export function adoptDifyApp(appId: string) {
  return request.post('/workflows/dify/adopt', { appId }) as Promise<WorkflowItem>
}

export interface WorkflowDifyBinding {
  workflowId: number
  engineType: 'LOCAL' | 'DIFY' | string
  appId?: string | null
  embedUrl?: string | null
  ready?: boolean
  boundTime?: string | null
}

export function fetchWorkflow(id: number) {
  return request.get(`/workflows/${id}`) as Promise<WorkflowItem>
}

export function fetchWorkflowDifyBinding(id: number) {
  return request.get(`/workflows/${id}/dify-binding`) as Promise<WorkflowDifyBinding>
}

export interface WorkflowDifyApp {
  appId: string
  name: string
  mode?: string
  description?: string
  /** Dify 侧最后更新时间（epoch 秒），0 表示未提供 */
  updatedAt?: number
  /** 已绑定该应用的本地流程 ID，null 表示可绑定 */
  boundWorkflowId?: number | null
  boundWorkflowName?: string | null
}

export function fetchWorkflowDifyApps() {
  return request.get('/workflows/dify/apps') as Promise<WorkflowDifyApp[]>
}

export function bindWorkflowDifyApp(id: number, data: { appId?: string; apiKey?: string } = {}) {
  return request.post(`/workflows/${id}/dify/bind`, data) as Promise<WorkflowDifyBinding>
}

export function validateWorkflow(data: WorkflowSaveRequest) {
  return request.post('/workflows/validate', data) as Promise<WorkflowValidation>
}

export function validateSavedWorkflow(id: number) {
  return request.get(`/workflows/${id}/validate`) as Promise<WorkflowValidation>
}

export function createWorkflow(data: WorkflowSaveRequest) {
  return request.post('/workflows', data) as Promise<WorkflowItem>
}

export function saveWorkflow(id: number, data: WorkflowSaveRequest) {
  return request.put(`/workflows/${id}`, data) as Promise<WorkflowItem>
}

export function publishWorkflow(id: number) {
  return request.post(`/workflows/${id}/publish`) as Promise<WorkflowItem>
}

export function disableWorkflow(id: number) {
  return request.post(`/workflows/${id}/disable`) as Promise<WorkflowItem>
}

export function runWorkflow(id: number, input: Record<string, any> = {}) {
  return request.post(`/workflows/${id}/run`, { input }) as Promise<WorkflowRun>
}

/** 异步试运行：提交即返回运行记录（状态 RUNNING），执行结果需轮询查询。 */
export function submitWorkflowRun(id: number, input: Record<string, any> = {}) {
  return request.post(`/workflows/${id}/run/async`, { input }) as Promise<WorkflowRun>
}

export function fetchWorkflowRun(runId: number) {
  return request.get(`/workflows/runs/${runId}`) as Promise<WorkflowRun>
}

export function cancelWorkflowRun(runId: number) {
  return request.post(`/workflows/runs/${runId}/cancel`) as Promise<WorkflowRun>
}

export function fetchWorkflowRuns(id: number) {
  return request.get(`/workflows/${id}/runs`) as Promise<WorkflowRun[]>
}

export function debugWorkflowNode(id: number, data: WorkflowDebugNodeRequest) {
  return request.post(`/workflows/${id}/debug/node`, data) as Promise<WorkflowDebugNodeResult>
}

export function debugWorkflowRun(id: number, data: WorkflowDebugRunRequest) {
  return request.post(`/workflows/${id}/debug/run`, data) as Promise<WorkflowRun>
}

export function resumeWorkflowDebug(id: number, runId: number) {
  return request.post(`/workflows/${id}/debug/resume`, { runId }) as Promise<WorkflowRun>
}

/** 节点目录：步骤编排的节点面板数据来源 */
export function fetchWorkflowNodes() {
  return request.get('/workflows/nodes') as Promise<WorkflowNodeSpec[]>
}

export function fetchWorkflowSteps(id: number) {
  return request.get(`/workflows/${id}/steps`) as Promise<WorkflowStepDetail>
}

/** 由当前图形定义生成步骤草案（不落库） */
export function convertWorkflowSteps(id: number) {
  return request.get(`/workflows/${id}/steps/convert`) as Promise<WorkflowStepDetail>
}

export function saveWorkflowSteps(id: number, steps: WorkflowStep[]) {
  return request.put(`/workflows/${id}/steps`, { steps }) as Promise<WorkflowStepDetail>
}

export function switchWorkflowMode(id: number, mode: 'DAG' | 'STEP') {
  return request.put(`/workflows/${id}/mode`, { mode }) as Promise<WorkflowItem>
}

export function fetchWorkflowVersions(id: number) {
  return request.get(`/workflows/${id}/versions`) as Promise<WorkflowVersion[]>
}

export function rollbackWorkflow(id: number, versionNo: number) {
  return request.post(`/workflows/${id}/rollback/${versionNo}`) as Promise<WorkflowItem>
}

/** 节点执行轨迹：按运行编号返回逐步骤状态与输入输出摘要 */
export function fetchRunNodeLogs(runId: number) {
  return request.get(`/workflows/runs/${runId}/node-logs`) as Promise<WorkflowNodeLog[]>
}
