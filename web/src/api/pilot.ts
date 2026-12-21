import request from './request'

export function fetchPilotStats() {
  return request.get('/pilot/stats') as Promise<any>
}

export function fetchPilotBatches(params: Record<string, unknown>) {
  return request.get('/pilot/batches', { params }) as Promise<any>
}

export function fetchPilotBatch(id: number) {
  return request.get(`/pilot/batches/${id}`) as Promise<any>
}

export function fetchPilotTaskOptions() {
  return request.get('/pilot/tasks/options') as Promise<any>
}

export function createPilotBatch(data: Record<string, unknown>) {
  return request.post('/pilot/batches', data) as Promise<any>
}

export function startPilotBatch(id: number) {
  return request.post(`/pilot/batches/${id}/start`) as Promise<any>
}

export function downloadPilotReport(id: number) {
  return request.get(`/pilot/batches/${id}/report`, { responseType: 'blob' }) as Promise<Blob>
}

export function downloadPilotConfig(id: number) {
  return request.get(`/pilot/batches/${id}/config-assets`, { responseType: 'blob' }) as Promise<Blob>
}

export function fetchSampleStats(params?: Record<string, unknown>) {
  return request.get('/pilot/samples/stats', { params }) as Promise<any>
}

export function fetchSamples(params: Record<string, unknown>) {
  return request.get('/pilot/samples', { params }) as Promise<any>
}

export function fetchSampleOptions(batchId: number) {
  return request.get('/pilot/samples/options', { params: { batchId } }) as Promise<any>
}

export function createSample(data: Record<string, unknown>) {
  return request.post('/pilot/samples', data) as Promise<any>
}
