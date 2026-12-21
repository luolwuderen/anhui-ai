import { describe, expect, it } from 'vitest'
import { dictItems, dictLabel, toDictCode, type DictMap } from '@/utils/dict'

const dicts: DictMap = {
  task_publish_status: [
    { code: 'DRAFT', name: '草稿' },
    { code: 'PUBLISHED', name: '已发布' }
  ],
  task_exec_mode: [{ code: 'AUTO', name: '自动执行', remark: '批次数据就绪即触发' }]
}

describe('字典工具', () => {
  it('按分类读取字典项，缺失分类返回空数组', () => {
    expect(dictItems(dicts, 'task_publish_status')).toHaveLength(2)
    expect(dictItems(dicts, 'not_exists')).toEqual([])
  })

  it('按 code 取展示名称，字典缺失时回退为 code', () => {
    expect(dictLabel(dicts, 'task_publish_status', 'DRAFT')).toBe('草稿')
    expect(dictLabel(dicts, 'task_publish_status', 'DISABLED')).toBe('DISABLED')
    expect(dictLabel(dicts, 'task_publish_status', '')).toBe('')
    expect(dictLabel(dicts, 'task_publish_status', null)).toBe('')
  })

  it('历史中文名称与大小写 code 都能归一为字典 code', () => {
    const items = dictItems(dicts, 'task_publish_status')
    expect(toDictCode(items, 'DRAFT')).toBe('DRAFT')
    expect(toDictCode(items, 'draft')).toBe('DRAFT')
    expect(toDictCode(items, '草稿')).toBe('DRAFT')
    expect(toDictCode(items, '已发布')).toBe('PUBLISHED')
  })

  it('无法识别的值返回空串', () => {
    const items = dictItems(dicts, 'task_publish_status')
    expect(toDictCode(items, 'UNKNOWN')).toBe('')
    expect(toDictCode(items, '')).toBe('')
    expect(toDictCode(items, undefined)).toBe('')
    expect(toDictCode([], 'DRAFT')).toBe('')
  })
})
