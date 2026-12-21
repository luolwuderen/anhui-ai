import request from './request'

/** Dify 接入配置：未启用或未配置时 ready=false，页面据此展示配置指引 */
export interface DifyConfig {
  enabled: boolean
  consoleBaseUrl: string
  apiBaseUrl: string
  appId: string
  apiKeyConfigured: boolean
  user: string
  timeoutSeconds: number
  embedUrl: string
  ready: boolean
  /** 是否开启同源代理（浏览器经本站 /dify/** 访问 Dify） */
  proxyEnabled: boolean
  proxyTarget: string
  proxyStripPrefix: boolean
  /** 工具接口令牌是否已配置（令牌不回传） */
  toolTokenConfigured: boolean
  notice: string
}

export interface DifyConnectivity {
  ok: boolean
  message: string
  elapsedMs: number
}

/** Dify 逐节点执行结果（原样透传，不同节点类型字段不同） */
export interface DifyRunStep {
  id?: string
  node_id?: string
  title?: string
  index?: number
  status?: string
  elapsed_time?: number
  inputs?: Record<string, any>
  outputs?: Record<string, any>
  error?: string | null
  created_at?: number
  [key: string]: any
}

export interface DifyRun {
  id: number
  runNo: string
  workflowId?: number | null
  appId: string
  taskId?: string | null
  difyRunId?: string | null
  responseMode: string
  status: string
  inputs: Record<string, any>
  outputs: Record<string, any>
  steps: DifyRunStep[]
  errorMessage?: string | null
  elapsedMs?: number | null
  totalTokens?: number | null
  totalSteps?: number | null
  operator?: string | null
  createTime?: string | null
}

export function fetchDifyConfig() {
  return request.get('/dify/config') as Promise<DifyConfig>
}

export function testDifyConnectivity() {
  return request.post('/dify/connectivity') as Promise<DifyConnectivity>
}

export function runDifyWorkflow(data: { workflowId?: number; inputs: Record<string, any> }) {
  // 阻塞模式运行耗时可能超过默认 60 秒，前端等待上限放宽到 5 分钟（后端 dify.timeout.seconds 仍生效）
  return request.post('/dify/runs', data, { timeout: 300000 }) as Promise<DifyRun>
}

export function fetchDifyRuns(workflowId?: number, limit = 20) {
  const params: Record<string, any> = { limit }
  if (workflowId) {
    params.workflowId = workflowId
  }
  return request.get('/dify/runs', { params }) as Promise<DifyRun[]>
}

export function fetchDifyRun(id: number) {
  return request.get(`/dify/runs/${id}`) as Promise<DifyRun>
}
