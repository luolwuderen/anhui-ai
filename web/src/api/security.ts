import request from './request'

export function fetchSecurityPolicy() {
  return request.get('/system/policy') as Promise<any>
}

export function fetchPolicyVersions() {
  return request.get('/system/policy/versions') as Promise<any[]>
}

export function saveSecurityPolicy(data: Record<string, unknown>) {
  return request.post('/system/policy', data) as Promise<any>
}

export function restorePolicyVersion(version: number) {
  return request.post(`/system/policy/restore/${version}`) as Promise<any>
}
