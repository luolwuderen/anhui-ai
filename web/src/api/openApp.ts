import request from './request'

export interface OpenApp {
  id: number
  appKey: string
  appName: string
  tenantId: number
  tenantName?: string | null
  status: number
  rateLimitQps?: number | null
  effectiveRateLimit?: number | null
  remark?: string | null
  createTime?: string | null
  lastAccessTime?: string | null
}

/** 密钥只在创建与重置时返回一次明文 */
export interface OpenAppSecret {
  id: number
  appKey: string
  appSecret: string
}

export interface OpenAppTenant {
  id: number
  tenantName: string
  status: number
}

export function fetchOpenApps(params: Record<string, unknown> = {}) {
  return request.get('/system/open-apps', { params }) as Promise<OpenApp[]>
}

/** 可绑定租户：仅启用租户 */
export function fetchOpenAppTenants() {
  return request.get('/system/open-apps/tenants') as Promise<OpenAppTenant[]>
}

export function createOpenApp(data: Record<string, unknown>) {
  return request.post('/system/open-apps', data) as Promise<OpenAppSecret>
}

export function updateOpenApp(id: number, data: Record<string, unknown>) {
  return request.put(`/system/open-apps/${id}`, data) as Promise<any>
}

export function changeOpenAppStatus(id: number, status: number) {
  return request.put(`/system/open-apps/${id}/status`, null, { params: { status } }) as Promise<any>
}

export function resetOpenAppSecret(id: number) {
  return request.post(`/system/open-apps/${id}/secret`) as Promise<OpenAppSecret>
}
