import request from './request'

export function fetchIndicatorTree(params: { category?: string; keyword?: string }) {
  return request.get('/indicator/tree', { params }) as Promise<any>
}

export function fetchIndicatorOptions() {
  return request.get('/indicator/options') as Promise<any[]>
}

export function fetchIndicator(id: number) {
  return request.get(`/indicator/${id}`) as Promise<any>
}

export function createIndicator(data: any) {
  return request.post('/indicator', data) as Promise<any>
}

export function updateIndicator(id: number, data: any) {
  return request.put(`/indicator/${id}`, data) as Promise<any>
}

export function updateIndicatorStatus(id: number, status: string) {
  return request.put(`/indicator/${id}/status`, null, { params: { status } }) as Promise<any>
}

export function moveIndicator(id: number, data: { targetParentId: number; keepCode: boolean }) {
  return request.post(`/indicator/${id}/move`, data) as Promise<any>
}

export function deleteIndicator(id: number) {
  return request.delete(`/indicator/${id}`) as Promise<any>
}

export function downloadIndicatorTemplate() {
  return request.get('/indicator/import/template', { responseType: 'blob' }) as Promise<Blob>
}

export function previewIndicatorImport(file: File) {
  const form = new FormData()
  form.append('file', file)
  return request.post('/indicator/import/preview', form, {
    headers: { 'Content-Type': 'multipart/form-data' }
  }) as Promise<any>
}

export function confirmIndicatorImport(rows: any[]) {
  return request.post('/indicator/import/confirm', rows) as Promise<any>
}

export function testIndicator(id: number, data: any) {
  return request.post(`/indicator/${id}/test`, data) as Promise<any>
}

export function testIndicatorFile(id: number, file: File) {
  const form = new FormData()
  form.append('file', file)
  return request.post(`/indicator/${id}/test-file`, form, {
    headers: { 'Content-Type': 'multipart/form-data' },
    timeout: 180000
  }) as Promise<any>
}

export function fetchIndicatorValues(params: { projectId?: number; indicatorId?: number }) {
  return request.get('/indicator/values', { params }) as Promise<any[]>
}

export function correctIndicatorValue(id: number, data: { value: string; reason?: string }) {
  return request.put(`/indicator/values/${id}/correct`, data) as Promise<any>
}

export function fetchIndicatorValueLogs(id: number) {
  return request.get(`/indicator/values/${id}/logs`) as Promise<any[]>
}

export function fetchSynonymPage(params: any) {
  return request.get('/indicator/synonyms/page', { params }) as Promise<any>
}

export function fetchSynonymStats() {
  return request.get('/indicator/synonyms/stats') as Promise<any>
}

export function fetchAvailableIndicatorOptions() {
  return request.get('/indicator/synonyms/indicator-options') as Promise<any[]>
}

export function createSynonym(data: any) {
  return request.post('/indicator/synonyms', data) as Promise<any>
}

export function updateSynonym(id: number, data: any) {
  return request.put(`/indicator/synonyms/${id}`, data) as Promise<any>
}

export function updateSynonymStatus(id: number, status: string) {
  return request.put(`/indicator/synonyms/${id}/status`, null, { params: { status } }) as Promise<any>
}

export function deleteSynonym(id: number) {
  return request.delete(`/indicator/synonyms/${id}`) as Promise<any>
}

export function trialSynonym(text: string) {
  return request.post('/indicator/synonyms/trial', { text }) as Promise<any>
}

export function fetchEvaluationReport(batchNo?: string) {
  return request.get('/indicator/evaluations/report', { params: { batchNo } }) as Promise<any>
}

export function runEvaluation() {
  return request.post('/indicator/evaluations/run') as Promise<any>
}
