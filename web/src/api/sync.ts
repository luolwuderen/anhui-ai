import request from './request'

export function fetchSyncOverview() {
  return request.get('/sync/overview') as Promise<any>
}

export function fetchSyncLogs(params: any) {
  return request.get('/sync/logs', { params }) as Promise<any>
}

export function fetchSyncBatches() {
  return request.get('/sync/batches') as Promise<any>
}

export function pullSync() {
  return request.post('/sync/pull') as Promise<any>
}

export function pushSync() {
  return request.post('/sync/push') as Promise<any>
}

export function retrySyncPush() {
  return request.post('/sync/push/retry') as Promise<any>
}

export function fetchSyncConfig() {
  return request.get('/sync/config') as Promise<any>
}

export function saveSyncConfig(data: any) {
  return request.put('/sync/config', data) as Promise<any>
}

export function testSyncConfig() {
  return request.post('/sync/config/test') as Promise<any>
}
