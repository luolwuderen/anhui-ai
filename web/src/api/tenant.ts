import request from './request'

export interface Tenant {
  id: number
  tenantCode: string
  tenantName: string
  status: number
  remark?: string | null
  createTime?: string | null
  updateTime?: string | null
}

export function fetchTenants(params: Record<string, unknown> = {}) {
  return request.get('/system/tenants', { params }) as Promise<Tenant[]>
}

/** 顶栏切换租户用，仅返回启用租户 */
export function fetchTenantOptions() {
  return request.get('/system/tenants/options') as Promise<Tenant[]>
}

export function createTenant(data: Record<string, unknown>) {
  return request.post('/system/tenants', data) as Promise<number>
}

export function updateTenant(id: number, data: Record<string, unknown>) {
  return request.put(`/system/tenants/${id}`, data) as Promise<any>
}

export function changeTenantStatus(id: number, status: number) {
  return request.put(`/system/tenants/${id}/status`, null, { params: { status } }) as Promise<any>
}
