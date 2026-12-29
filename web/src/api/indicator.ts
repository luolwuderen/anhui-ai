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

/**
 * 上传本地材料试提取。
 * promptExtract 为页面当前填写的 AI 指标提取提示词，作为本次提取词透传给模型。
 */
export function testIndicatorFile(id: number, file: File, promptExtract?: string) {
  const form = new FormData()
  form.append('file', file)
  // 仅在有提示词时追加，后端未收到时回退指标已保存配置
  if (promptExtract) {
    form.append('promptExtract', promptExtract)
  }
  return request.post(`/indicator/${id}/test-file`, form, {
    headers: { 'Content-Type': 'multipart/form-data' },
    timeout: 180000
  }) as Promise<any>
}

/**
 * AI 美化指标提取提示词。
 * promptExtract 为空时由模型根据指标信息生成初版提示词，返回优化后的正文。
 */
export function polishIndicatorPrompt(
  id: number,
  data: { promptExtract: string; name?: string; fragmentMode?: string }
) {
  return request.post(`/indicator/${id}/polish-prompt`, data, { timeout: 120000 }) as Promise<string>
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
