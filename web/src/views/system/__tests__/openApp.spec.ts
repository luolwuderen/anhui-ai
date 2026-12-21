import { flushPromises, mount } from '@vue/test-utils'
import { beforeEach, describe, expect, it, vi } from 'vitest'

const mocks = vi.hoisted(() => ({
  fetchOpenApps: vi.fn(),
  fetchOpenAppTenants: vi.fn(),
  createOpenApp: vi.fn(),
  updateOpenApp: vi.fn(),
  changeOpenAppStatus: vi.fn(),
  resetOpenAppSecret: vi.fn()
}))

const feedback = vi.hoisted(() => ({
  success: vi.fn(),
  warning: vi.fn(),
  error: vi.fn(),
  confirm: vi.fn()
}))

vi.mock('@/api/openApp', () => mocks)

vi.mock('element-plus', async (importOriginal) => {
  const actual = await importOriginal<typeof import('element-plus')>()
  return {
    ...actual,
    ElMessage: {
      success: feedback.success,
      warning: feedback.warning,
      error: feedback.error
    },
    ElMessageBox: { confirm: feedback.confirm }
  }
})

import OpenAppPage from '@/views/system/openApp.vue'

const apps = [
  {
    id: 1,
    appKey: 'ak0000000000000000000001',
    appName: '市财政数据交换平台',
    tenantId: 1,
    tenantName: '默认租户',
    status: 1,
    rateLimitQps: null,
    effectiveRateLimit: 60,
    remark: '对接预算一体化系统',
    createTime: '2026-12-14 10:00:00',
    lastAccessTime: '2026-12-14 12:00:00'
  }
]

beforeEach(() => {
  vi.clearAllMocks()
  mocks.fetchOpenApps.mockResolvedValue(apps)
  mocks.fetchOpenAppTenants.mockResolvedValue([{ id: 1, tenantName: '默认租户', status: 1 }])
  mocks.createOpenApp.mockResolvedValue({
    id: 2,
    appKey: 'ak0000000000000000000002',
    appSecret: 'secret-value-for-test'
  })
  mocks.updateOpenApp.mockResolvedValue({})
  mocks.changeOpenAppStatus.mockResolvedValue({})
  mocks.resetOpenAppSecret.mockResolvedValue({
    id: 1,
    appKey: 'ak0000000000000000000001',
    appSecret: 'rotated-secret-value'
  })
  feedback.confirm.mockResolvedValue('confirm')
})

function mountPage() {
  return mount(OpenAppPage, {
    global: { directives: { perm: () => undefined } }
  })
}

describe('开放应用页', () => {
  it('渲染开放应用列表并显示生效限流额度', async () => {
    const wrapper = mountPage()
    await flushPromises()

    expect(wrapper.text()).toContain('市财政数据交换平台')
    expect(wrapper.text()).toContain('ak0000000000000000000001')
    expect(wrapper.text()).toContain('默认租户')
    expect(wrapper.text()).toContain('60 次/窗口')
  })

  it('新建开放应用后弹出一次性密钥', async () => {
    const wrapper = mountPage()
    await flushPromises()

    const createButton = wrapper.findAll('button').find((item) => item.text().includes('新建开放应用'))
    await createButton!.trigger('click')

    const saveButton = wrapper.findAll('button').find((item) => item.text().includes('保存'))
    await saveButton!.trigger('click')
    expect(feedback.warning).toHaveBeenCalled()
    expect(mocks.createOpenApp).not.toHaveBeenCalled()

    const inputs = wrapper.findAll('.modal input')
    await inputs[0].setValue('区县数据平台')
    await saveButton!.trigger('click')
    await flushPromises()

    expect(mocks.createOpenApp).toHaveBeenCalledWith(
      expect.objectContaining({ appName: '区县数据平台', tenantId: 1 })
    )
    expect(wrapper.text()).toContain('应用密钥（仅显示一次）')
    const secretInputs = wrapper.findAll('.modal input')
    expect((secretInputs[1].element as HTMLInputElement).value).toBe('secret-value-for-test')
    expect(feedback.success).toHaveBeenCalled()
  })

  it('重置密钥需二次确认，并回显新密钥', async () => {
    const wrapper = mountPage()
    await flushPromises()

    const resetButton = wrapper.findAll('button').find((item) => item.text() === '重置密钥')
    await resetButton!.trigger('click')
    await flushPromises()

    expect(feedback.confirm).toHaveBeenCalled()
    expect(mocks.resetOpenAppSecret).toHaveBeenCalledWith(1)
    const secretInputs = wrapper.findAll('.modal input')
    expect((secretInputs[1].element as HTMLInputElement).value).toBe('rotated-secret-value')
  })

  it('停用应用需二次确认后调用状态接口', async () => {
    const wrapper = mountPage()
    await flushPromises()

    const disableButton = wrapper.findAll('button').find((item) => item.text() === '停用')
    await disableButton!.trigger('click')
    await flushPromises()

    expect(feedback.confirm).toHaveBeenCalled()
    expect(mocks.changeOpenAppStatus).toHaveBeenCalledWith(1, 0)
  })
})
