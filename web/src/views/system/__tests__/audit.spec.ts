import { flushPromises, mount } from '@vue/test-utils'
import { beforeEach, describe, expect, it, vi } from 'vitest'

const mocks = vi.hoisted(() => ({
  fetchAuditLogs: vi.fn(),
  fetchDicts: vi.fn()
}))

vi.mock('@/api/system', () => mocks)

vi.mock('vue-router', () => ({ useRoute: () => ({ query: {} }) }))

vi.mock('element-plus', async (importOriginal) => {
  const actual = await importOriginal<typeof import('element-plus')>()
  return {
    ...actual,
    ElMessage: { success: vi.fn(), warning: vi.fn(), error: vi.fn() }
  }
})

import AuditPage from '@/views/system/audit.vue'

const records = [
  {
    id: 1,
    username: 'admin',
    module: '用户管理',
    action: '新建用户',
    target: 'UserController.create',
    result: 'SUCCESS',
    detail: '执行成功',
    ip: '127.0.0.1',
    createTime: '2026-12-12T10:00:00'
  },
  {
    id: 2,
    username: 'secadmin',
    module: '角色管理',
    action: '删除角色',
    target: 'RoleController.delete',
    result: 'FAIL',
    detail: '三员角色不可删除',
    ip: '127.0.0.1',
    createTime: '2026-12-12T11:00:00'
  }
]

beforeEach(() => {
  vi.clearAllMocks()
  mocks.fetchAuditLogs.mockResolvedValue({ records, total: 2 })
  mocks.fetchDicts.mockResolvedValue({
    audit_result: [
      { code: 'SUCCESS', name: '成功', remark: 'green' },
      { code: 'FAIL', name: '失败', remark: 'red' }
    ]
  })
})

function mountPage() {
  return mount(AuditPage, {
    global: { directives: { perm: () => undefined } }
  })
}

describe('操作日志页', () => {
  it('加载日志并按字典展示结果与时间', async () => {
    const wrapper = mountPage()
    await flushPromises()

    expect(wrapper.text()).toContain('admin')
    expect(wrapper.text()).toContain('用户管理')
    expect(wrapper.text()).toContain('成功')
    expect(wrapper.text()).toContain('失败')
    expect(wrapper.text()).toContain('2026-12-12 10:00:00')
    expect(wrapper.text()).toContain('共 2 条')
  })

  it('关键字查询回到第一页并携带条件', async () => {
    const wrapper = mountPage()
    await flushPromises()

    await wrapper.find('input').setValue('secadmin')
    const searchButton = wrapper.findAll('button').find((item) => item.text().includes('查询'))
    await searchButton!.trigger('click')
    await flushPromises()

    expect(mocks.fetchAuditLogs).toHaveBeenCalledTimes(2)
    expect(mocks.fetchAuditLogs.mock.calls[1][0]).toMatchObject({
      keyword: 'secadmin',
      pageNum: 1
    })
  })
})
