import request from './request'

export function fetchProjectFinance(projectId: number | string) {
  return request.get(`/projects/${projectId}/finance`) as Promise<any>
}

export function saveProjectBudget(projectId: number | string, row: Record<string, unknown>) {
  return request.post(`/projects/${projectId}/finance/budgets`, row) as Promise<any>
}

export function deleteProjectBudget(projectId: number | string, rowId: number) {
  return request.delete(`/projects/${projectId}/finance/budgets/${rowId}`) as Promise<void>
}

export function saveProjectRevenue(projectId: number | string, row: Record<string, unknown>) {
  return request.post(`/projects/${projectId}/finance/revenues`, row) as Promise<any>
}

export function deleteProjectRevenue(projectId: number | string, rowId: number) {
  return request.delete(`/projects/${projectId}/finance/revenues/${rowId}`) as Promise<void>
}
