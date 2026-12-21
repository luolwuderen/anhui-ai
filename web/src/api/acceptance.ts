import request from './request'

export function fetchComplianceStats() {
  return request.get('/acceptance/compliance/stats') as Promise<any>
}

export function fetchCompliancePage(params: Record<string, unknown>) {
  return request.get('/acceptance/compliance', { params }) as Promise<any>
}

export function updateCompliance(id: number, data: Record<string, unknown>) {
  return request.put(`/acceptance/compliance/${id}`, data) as Promise<any>
}

export function downloadComplianceCsv() {
  return request.get('/acceptance/compliance/export', { responseType: 'blob' }) as Promise<Blob>
}

export function fetchAcceptanceStats() {
  return request.get('/acceptance/cases/stats') as Promise<any>
}

export function fetchAcceptancePage(params: Record<string, unknown>) {
  return request.get('/acceptance/cases', { params }) as Promise<any>
}

export function updateAcceptanceCase(id: number, data: Record<string, unknown>) {
  return request.put(`/acceptance/cases/${id}`, data) as Promise<any>
}

export function downloadAcceptanceCsv() {
  return request.get('/acceptance/cases/export', { responseType: 'blob' }) as Promise<Blob>
}
