import request from './request'

export function fetchTasks(params: Record<string, unknown>) {
  return request.get('/tasks', { params }) as Promise<any>
}

export function fetchTaskDetail(id: number) {
  return request.get(`/tasks/${id}`) as Promise<any>
}

export function createTask(data: Record<string, unknown>) {
  return request.post('/tasks', data) as Promise<any>
}

export function updateTask(id: number, data: Record<string, unknown>) {
  return request.put(`/tasks/${id}`, data) as Promise<any>
}

export function publishTask(id: number) {
  return request.put(`/tasks/${id}/publish`) as Promise<any>
}

export function disableTask(id: number) {
  return request.put(`/tasks/${id}/disable`) as Promise<any>
}

export function deleteTask(id: number) {
  return request.delete(`/tasks/${id}`) as Promise<any>
}

export function fetchProjects(params: Record<string, unknown>) {
  return request.get('/projects', { params }) as Promise<any>
}

export function fetchProjectOptions() {
  return request.get('/projects/options') as Promise<any>
}
