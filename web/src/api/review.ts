import request from './request'

export function fetchReviewTasks() {
  return request.get('/reviews/tasks') as Promise<any>
}

export function fetchReviewProjects(params: Record<string, unknown>) {
  return request.get('/reviews/projects', { params }) as Promise<any>
}

export function fetchReviewDetail(runProjectId: number) {
  return request.get(`/reviews/projects/${runProjectId}`) as Promise<any>
}

export function fetchReviewReport(runProjectId: number) {
  return request.get(`/reviews/projects/${runProjectId}/report`) as Promise<any>
}

export function confirmReviewItem(runProjectId: number, itemId: number, data: Record<string, unknown>) {
  return request.post(`/reviews/projects/${runProjectId}/items/${itemId}/confirm`, data) as Promise<any>
}

export function submitReview(runProjectId: number, data: Record<string, unknown>) {
  return request.post(`/reviews/projects/${runProjectId}/submit`, data) as Promise<any>
}

export function batchReview(data: Record<string, unknown>) {
  return request.post('/reviews/batch', data) as Promise<any>
}
