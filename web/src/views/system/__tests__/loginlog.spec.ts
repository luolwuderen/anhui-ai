import { flushPromises, mount } from '@vue/test-utils'
import { beforeEach, describe, expect, it, vi } from 'vitest'

const mocks = vi.hoisted(() => ({
  fetchLoginLogs: vi.fn(),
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

import LoginLogPage from '@/views/system/loginlog.vue'

const records = [
  {
    id: 1,
    username: 'admin',
    realName: '张伟',
    deptName: '评审中心',
    ip: '127.0.0.1',
    client: 'Chrome',
    loginType: 'LOCAL',
    success: 1,
    failReason: null,
    createTime: '2026-12-12T09:00:00'
  },
  {
    id: 2,
    username: 'admin',
    realName: '张伟',
    deptName: '评审中心',
    ip: '127.0.0.1',
    client: 'Chrome',
    loginType: 'SSO',
    success: 0,
    failReason: '统一身份认证账号未建立映射',
    createTime: '2026-12-12T09:05:00'
  }
]

beforeEach(() => {
  vi.clearAllMocks()
  mocks.fetchLoginLogs.mockResolvedValue({ records, total: 2 })
  mocks.fetchDicts.mockResolvedValue({
    login_type: [
      { code: 'LOCAL', name: '本地认证', remark: 'blue' },
      { code: 'SSO', name: '统一身份认证', remark: 'green' }
    ],
    login_success: [
      { code: '1', name: '成功', remark: 'green' },
      { code: '0', name: '失败', remark: 'red' }
    ]
  })
})

function mountPage() {
  return mount(LoginLogPage, {
    global: { directives: { perm: () => undefined } }
  })
}

describe('登录日志页', () => {
  it('加载登录日志并展示登录方式与失败原因', async () => {
    const wrapper = mountPage()
    await flushPromises()

    expect(wrapper.text()).toContain('本地认证')
    expect(wrapper.text()).toContain('统一身份认证')
    expect(wrapper.text()).toContain('统一身份认证账号未建立映射')
    expect(wrapper.text()).toContain('2026-12-12 09:05:00')
    expect(wrapper.text()).toContain('共 2 条')
  })

  it('按登录结果筛选时携带 success 参数', async () => {
    const wrapper = mountPage()
    await flushPromises()

    const selects = wrapper.findAll('select')
    await selects[2].setValue(0)
    await flushPromises()

    expect(mocks.fetchLoginLogs).toHaveBeenLastCalledWith(
      expect.objectContaining({ success: 0, pageNum: 1 })
    )
  })
})
