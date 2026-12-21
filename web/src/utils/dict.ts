export interface DictItem {
  code: string
  name: string
  remark?: string | null
}

export type DictMap = Record<string, DictItem[]>

export function dictItems(map: DictMap, typeCode: string): DictItem[] {
  return map[typeCode] || []
}

/** 按字典 code 取展示名称，字典缺失时回退为原始 code */
export function dictLabel(map: DictMap, typeCode: string, code?: string | null): string {
  if (!code) {
    return ''
  }
  const hit = dictItems(map, typeCode).find((item) => item.code === code)
  return hit ? hit.name : code
}

/** 兼容历史配置：同时接受字典 code 与名称，统一归一为 code */
export function toDictCode(items: DictItem[], value?: string | null): string {
  if (!value) {
    return ''
  }
  const raw = String(value)
  const hit =
    items.find((item) => item.code.toLowerCase() === raw.toLowerCase()) ||
    items.find((item) => item.name === raw)
  return hit ? hit.code : ''
}
