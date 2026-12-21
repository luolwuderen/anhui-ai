import request from './request'

export function fetchReportStats() {
  return request.get('/reports/stats') as Promise<any>
}

export function fetchReports(params: Record<string, unknown>) {
  return request.get('/reports', { params }) as Promise<any>
}

export function fetchReportDetail(id: number) {
  return request.get(`/reports/${id}`) as Promise<any>
}

export function downloadReport(id: number) {
  return request.get(`/reports/${id}/download`, { responseType: 'blob' }) as Promise<Blob>
}

export function archiveReport(id: number) {
  return request.post(`/reports/${id}/archive`) as Promise<any>
}

export function markReportCase(id: number, data: Record<string, unknown>) {
  return request.post(`/reports/${id}/case`, data) as Promise<any>
}

export function fetchReportAnnotations(id: number) {
  return request.get(`/reports/${id}/annotations`) as Promise<any>
}

export function addReportAnnotation(id: number, data: Record<string, unknown>) {
  return request.post(`/reports/${id}/annotations`, data) as Promise<any>
}

export function deleteReportAnnotation(id: number, annotationId: number) {
  return request.delete(`/reports/${id}/annotations/${annotationId}`) as Promise<any>
}

export function fetchReportTemplates() {
  return request.get('/report-templates') as Promise<any>
}

export function fetchReportTemplate(id: number) {
  return request.get(`/report-templates/${id}`) as Promise<any>
}

export function createReportTemplate(data: Record<string, unknown>) {
  return request.post('/report-templates', data) as Promise<any>
}

export function renameReportTemplate(id: number, name: string) {
  return request.put(`/report-templates/${id}/rename`, { name }) as Promise<any>
}

export function saveReportTemplate(id: number, data: Record<string, unknown>) {
  return request.put(`/report-templates/${id}`, data) as Promise<any>
}

export function fetchReportTemplateVersions(id: number) {
  return request.get(`/report-templates/${id}/versions`) as Promise<any>
}

export function rollbackReportTemplate(id: number, versionId: number) {
  return request.post(`/report-templates/${id}/versions/${versionId}/rollback`) as Promise<any>
}

export function importReportTemplate(file: File) {
  const form = new FormData()
  form.append('file', file)
  return request.post('/report-templates/import', form) as Promise<any>
}
