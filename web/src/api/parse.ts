import request from './request'

export function fetchParseTasks(params: any) {
  return request.get('/parse/tasks', { params }) as Promise<any>
}

export function fetchParseStats() {
  return request.get('/parse/stats') as Promise<any>
}

export function fetchParseLogs(id: number) {
  return request.get(`/parse/tasks/${id}/logs`) as Promise<any>
}

export function createParseTask(data: { projectId: number; fileName: string; fileUrl?: string }) {
  return request.post('/parse/tasks', data) as Promise<any>
}

export function executeParseTask(id: number) {
  return request.post(`/parse/tasks/${id}/execute`) as Promise<any>
}
