import request from './request'

export function fetchAiUsageSummary(days = 14) {
  return request.get('/ai/usage/summary', { params: { days } }) as Promise<any>
}

export function fetchResourceQueues() {
  return request.get('/ai/usage/queues') as Promise<any>
}

export function exportAiUsage(days = 30) {
  return request.get('/ai/usage/export', { params: { days }, responseType: 'blob' }) as Promise<Blob>
}

export function askAiAssistant(data: { query: string; libId?: number; topK?: number }) {
  return request.post('/ai/assistant/ask', data) as Promise<any>
}

export function fetchRagEvalCases(params?: { libId?: number; status?: string }) {
  return request.get('/ai/rag-eval/cases', { params }) as Promise<any>
}

export function saveRagEvalCase(data: any, id?: number) {
  return id ? (request.put(`/ai/rag-eval/cases/${id}`, data) as Promise<any>)
    : (request.post('/ai/rag-eval/cases', data) as Promise<any>)
}

export function deleteRagEvalCase(id: number) {
  return request.delete(`/ai/rag-eval/cases/${id}`) as Promise<any>
}

export function runRagEval(data: { libId?: number; topK?: number }) {
  return request.post('/ai/rag-eval/run', data) as Promise<any>
}

export function fetchRagEvalBatches() {
  return request.get('/ai/rag-eval/batches') as Promise<any>
}

export function fetchRagEvalBoard(params?: { limit?: number; libId?: number }) {
  return request.get('/ai/rag-eval/board', { params }) as Promise<any>
}

export function fetchRagEvalCompare(params: { baseId: number; targetId: number }) {
  return request.get('/ai/rag-eval/compare', { params }) as Promise<any>
}

export function fetchRagEvalDetails(batchId: number) {
  return request.get(`/ai/rag-eval/batches/${batchId}/details`) as Promise<any>
}

export function fetchAiProviders() {
  return request.get('/ai/providers') as Promise<any>
}

export function saveAiProvider(code: string, data: any) {
  return request.put(`/ai/providers/${code}`, data) as Promise<any>
}

export function switchAiProvider(provider: string) {
  return request.put('/ai/providers/active', { provider }) as Promise<any>
}

export function saveAiSceneRoutes(routes: Array<{ scene: string; providerCode: string }>) {
  return request.put('/ai/providers/scenes', { routes }) as Promise<any>
}

export function testAiProvider(code: string) {
  return request.post(`/ai/providers/${code}/test`) as Promise<any>
}

export function fetchAiServices() {
  return request.get('/ai/services') as Promise<any>
}

export function saveAiService(code: string, data: any) {
  return request.put(`/ai/services/${code}`, data) as Promise<any>
}

export function testAiService(code: string) {
  return request.post(`/ai/services/${code}/test`) as Promise<any>
}

export function exportRagEvalBatch(batchId: number) {
  return request.get(`/ai/rag-eval/batches/${batchId}/export`, { responseType: 'blob' }) as Promise<Blob>
}

export function fetchAiPrompts(params?: { scene?: string }) {
  return request.get('/ai/prompts', { params }) as Promise<any>
}

export function fetchAiPrompt(id: number) {
  return request.get(`/ai/prompts/${id}`) as Promise<any>
}

export function createAiPrompt(data: any) {
  return request.post('/ai/prompts', data) as Promise<any>
}

export function updateAiPrompt(id: number, data: any) {
  return request.put(`/ai/prompts/${id}`, data) as Promise<any>
}

export function publishAiPrompt(id: number) {
  return request.post(`/ai/prompts/${id}/publish`) as Promise<any>
}

export function copyAiPrompt(id: number) {
  return request.post(`/ai/prompts/${id}/copy`) as Promise<any>
}

export function deleteAiPrompt(id: number) {
  return request.delete(`/ai/prompts/${id}`) as Promise<any>
}

export function runAiPromptAb(data: any) {
  return request.post('/ai/prompts/ab/run', data) as Promise<any>
}

export function fetchAiPromptAbHistory(params?: { scene?: string }) {
  return request.get('/ai/prompts/ab/history', { params }) as Promise<any>
}

export function fetchAiPromptAbDetail(id: number) {
  return request.get(`/ai/prompts/ab/${id}`) as Promise<any>
}
