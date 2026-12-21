import request from './request'

export function fetchExecTasks(params: Record<string, unknown>) {
  return request.get('/task-runs/overview', { params }) as Promise<any>
}

export function fetchExecWorkbench(taskId: number) {
  return request.get(`/task-runs/tasks/${taskId}`) as Promise<any>
}

export function fetchExecRecords(taskId: number) {
  return request.get(`/task-runs/tasks/${taskId}/records`) as Promise<any>
}

export function executeTask(taskId: number) {
  return request.post(`/task-runs/tasks/${taskId}/execute`) as Promise<any>
}

export function stopTaskRun(runId: number) {
  return request.post(`/task-runs/${runId}/stop`) as Promise<any>
}

/** 项目级规则命中：该项目在该任务最近一轮的审核项 */
export function fetchProjectRuleHits(taskId: number, projectId: number) {
  return request.get(`/task-runs/tasks/${taskId}/projects/${projectId}/rule-hits`) as Promise<any[]>
}

/** 项目级指标提取值：人工修正值优先，其次取最新轮次 */
export function fetchProjectIndicators(taskId: number, projectId: number) {
  return request.get(`/task-runs/tasks/${taskId}/projects/${projectId}/indicators`) as Promise<any[]>
}

/** 项目知识库：优先按 project_id 检索项目级知识库，无项目库时回落全库，scope 标明实际口径 */
export interface ProjectKnowledgeVO {
  scope: 'PROJECT' | 'GLOBAL' | string
  libId?: number
  libName?: string
  results: any[]
}

export function fetchProjectKnowledge(taskId: number, projectId: number) {
  return request.get(`/task-runs/tasks/${taskId}/projects/${projectId}/knowledge`) as Promise<ProjectKnowledgeVO>
}
