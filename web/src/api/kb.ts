import request from './request'

export function fetchKbLibs() {
  return request.get('/kb/libs') as Promise<any>
}

export function createKbLib(data: {
  name: string
  type: string
  description?: string
  scope?: string
  projectId?: number | null
  parentId?: number
  regionCodes?: string
  sliceStrategy?: string
  sliceConfig?: string | null
}) {
  return request.post('/kb/libs', data) as Promise<any>
}

export function updateKbSliceStrategy(libId: number, data: { sliceStrategy: string; sliceConfig?: string | null }) {
  return request.put(`/kb/libs/${libId}/slice-strategy`, data) as Promise<any>
}

export function updateKbLib(
  libId: number,
  data: {
    name: string
    type: string
    description?: string
    parentId?: number
    regionCodes?: string
    sliceStrategy?: string
    sliceConfig?: string | null
  }
) {
  return request.put(`/kb/libs/${libId}`, data) as Promise<any>
}

export function updateKbLibStatus(libId: number, status: 'ENABLED' | 'DISABLED') {
  return request.put(`/kb/libs/${libId}/status`, { status }) as Promise<any>
}

export function fetchKbDocs(params: any) {
  return request.get('/kb/docs', { params }) as Promise<any>
}

export function uploadKbDoc(libId: number, file: File) {
  const form = new FormData()
  form.append('libId', String(libId))
  form.append('file', file)
  return request.post('/kb/docs/upload', form, {
    headers: { 'Content-Type': 'multipart/form-data' }
  }) as Promise<any>
}

export function indexKbDoc(id: number) {
  return request.post(`/kb/docs/${id}/index`) as Promise<any>
}

export function deleteKbDoc(id: number) {
  return request.delete(`/kb/docs/${id}`) as Promise<any>
}

export function searchKb(params: { query: string; libId?: number; topK?: number }) {
  return request.get('/kb/search', { params }) as Promise<any>
}

export function fetchSliceStrategy() {
  return request.get('/kb/slice-strategy') as Promise<any>
}

export function previewSlice(data: {
  docId?: number
  content?: string
  chunkSize?: number
  overlap?: number
  sectionMax?: number
  tableMax?: number
  headingDetect?: boolean
}) {
  return request.post('/kb/slice-preview', data) as Promise<any>
}

export function reindexKbLib(libId: number) {
  return request.post(`/kb/libs/${libId}/reindex`) as Promise<any>
}

export function searchKbBatch(data: { queries: string[]; libId?: number; topK?: number }) {
  return request.post('/kb/search/batch', data) as Promise<any>
}

export function fetchSearchCacheStats() {
  return request.get('/kb/search-cache/stats') as Promise<any>
}

export function clearSearchCache() {
  return request.post('/kb/search-cache/clear') as Promise<any>
}
