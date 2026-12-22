import request from './request'

export interface RegionNode {
  code: string
  name: string
  parentCode: string
  level: number
  children?: RegionNode[]
}

export function fetchRegionTree() {
  return request.get('/regions/tree') as Promise<RegionNode[]>
}
