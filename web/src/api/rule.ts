import request from './request'

export function fetchRuleTree(params: { keyword?: string; status?: string }) {
  return request.get('/rule/tree', { params }) as Promise<any>
}

export function fetchRuleOptions() {
  return request.get('/rule/options') as Promise<any[]>
}

export function fetchRuleCategories() {
  return request.get('/rule/categories') as Promise<any[]>
}

export function createRuleCategory(data: { parentId?: number | null; name: string }) {
  return request.post('/rule/categories', data) as Promise<any>
}

export function updateRuleCategory(
  id: number,
  data: { parentId?: number | null; name: string }
) {
  return request.put(`/rule/categories/${id}`, data) as Promise<any>
}

export function deleteRuleCategory(id: number) {
  return request.delete(`/rule/categories/${id}`) as Promise<any>
}

export function fetchRuleDetail(id: number) {
  return request.get(`/rule/${id}`) as Promise<any>
}

export function createRule(data: any) {
  return request.post('/rule', data) as Promise<any>
}

export function updateRule(id: number, data: any) {
  return request.put(`/rule/${id}`, data) as Promise<any>
}

export function updateRuleStatus(id: number, status: string) {
  return request.put(`/rule/${id}/status`, null, { params: { status } }) as Promise<any>
}

export function deleteRule(id: number) {
  return request.delete(`/rule/${id}`) as Promise<any>
}

export function batchUpdateRuleStatus(ids: number[], status: string) {
  return request.put('/rule/batch/status', { ids, status }) as Promise<any>
}

export function batchDeleteRules(ids: number[]) {
  return request.post('/rule/batch/delete', { ids }) as Promise<any>
}

export function testRuleExpression(data: { expression: string; sampleData: Record<string, any> }) {
  return request.post('/rule/test', data) as Promise<any>
}

export function testRuleById(id: number, sampleData: Record<string, any>) {
  return request.post(`/rule/${id}/test`, { sampleData }) as Promise<any>
}

export function runAiRule(id: number, text: string) {
  return request.post(`/rule/${id}/ai-test`, { text }) as Promise<any>
}

export function fetchRuleHistory(id: number) {
  return request.get(`/rule/${id}/history`) as Promise<any[]>
}

export function fetchRuleCases(id: number) {
  return request.get(`/rule/${id}/cases`) as Promise<any[]>
}

export function createRuleCase(id: number, data: any) {
  return request.post(`/rule/${id}/cases`, data) as Promise<any>
}

export function updateRuleCase(caseId: number, data: any) {
  return request.put(`/rule/cases/${caseId}`, data) as Promise<any>
}

export function deleteRuleCase(caseId: number) {
  return request.delete(`/rule/cases/${caseId}`) as Promise<any>
}

export function runRuleCases(id: number) {
  return request.post(`/rule/${id}/cases/run`) as Promise<any>
}

export function runAllRuleCases() {
  return request.post('/rule/cases/run-all') as Promise<any>
}

export function fetchStrategyPage(params: any) {
  return request.get('/rule/strategies/page', { params }) as Promise<any>
}

export function fetchStrategyDetail(id: number) {
  return request.get(`/rule/strategies/${id}`) as Promise<any>
}

export function createStrategy(data: any) {
  return request.post('/rule/strategies', data) as Promise<any>
}

export function updateStrategy(id: number, data: any) {
  return request.put(`/rule/strategies/${id}`, data) as Promise<any>
}

export function updateStrategyStatus(id: number, status: string) {
  return request.put(`/rule/strategies/${id}/status`, null, { params: { status } }) as Promise<any>
}

export function deleteStrategy(id: number) {
  return request.delete(`/rule/strategies/${id}`) as Promise<any>
}

export function resolveStrategyRules(params: { projectType?: string; fundField?: string; projectId?: number }) {
  return request.get('/rule/strategies/resolve', { params }) as Promise<any>
}

export function fetchRuleExclusions(projectId?: number) {
  return request.get('/rule/strategies/exclusions', { params: { projectId } }) as Promise<any[]>
}

export function excludeProjectRule(data: any) {
  return request.post('/rule/strategies/exclusions', data) as Promise<any>
}

export function restoreProjectRule(id: number) {
  return request.post(`/rule/strategies/exclusions/${id}/restore`) as Promise<any>
}

export function fetchConclusionConfig() {
  return request.get('/rule/conclusions/config') as Promise<any>
}

export function saveConclusionConfig(data: any) {
  return request.put('/rule/conclusions/config', { config: data }) as Promise<any>
}

export function previewConclusion(data: any) {
  return request.post('/rule/conclusions/preview', data) as Promise<any>
}
