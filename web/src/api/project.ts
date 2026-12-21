import request from './request'

export function fetchProjectArchive(id: number) {
  return request.get(`/projects/${id}/archive`) as Promise<any>
}

export function fetchProjectCandidates() {
  return request.get('/projects/candidates') as Promise<any>
}

export function importProjectRows(source: string, projects: any[]) {
  return request.post('/projects/import', { source, projects }) as Promise<any>
}

export function parseProjectExcel(file: File) {
  const form = new FormData()
  form.append('file', file)
  return request.post('/projects/import/excel', form, {
    headers: { 'Content-Type': 'multipart/form-data' }
  }) as Promise<any>
}

export function deleteProjects(ids: number[]) {
  return request.delete('/projects/batch', { data: { ids } }) as Promise<any>
}

export function fetchProjectMembers(id: number) {
  return request.get(`/projects/${id}/members`) as Promise<any>
}

export function saveProjectMembers(id: number, members: any[]) {
  return request.put(`/projects/${id}/members`, { members }) as Promise<any>
}

export function fetchMemberCandidates(keyword?: string) {
  return request.get('/projects/member-candidates', { params: { keyword } }) as Promise<any>
}
