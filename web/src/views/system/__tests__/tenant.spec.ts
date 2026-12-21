import { flushPromises, mount } from '@vue/test-utils'
import { beforeEach, describe, expect, it, vi } from 'vitest'

const mocks = vi.hoisted(() => ({
  fetchTenants: vi.fn(),
  fetchTenantOptions: vi.fn(),
  createTenant: vi.fn(),
  updateTenant: vi.fn(),
  changeTenantStatus: vi.fn()
}))

const feedback = vi.hoisted(() => ({
  success: vi.fn(),
  warning: vi.fn(),
  error: vi.fn(),
  confirm: vi.fn()
}))

vi.mock('@/api/tenant', () => mocks)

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

import TenantPage from '@/views/system/tenant.vue'

const tenants = [
  {
    id: 1,
    tenantCode: 'DEFAULT',
    tenantName: '默认租户',
    status: 1,
    remark: '系统内置默认租户',
    createTime: '2026-12-14 10:00:00'
  },
  {
    id: 2,
    tenantCode: 'CITY_B',
    tenantName: 'B 市财政局',
    status: 1,
    remark: null,
    createTime: '2026-12-14 11:00:00'
  }
]

beforeEach(() => {
  vi.clearAllMocks()
  mocks.fetchTenants.mockResolvedValue(tenants)
  mocks.createTenant.mockResolvedValue(3)
  mocks.updateTenant.mockResolvedValue({})
  mocks.changeTenantStatus.mockResolvedValue({})
  feedback.confirm.mockResolvedValue('confirm')
})

function mountPage() {
  return mount(TenantPage, {
    global: { directives: { perm: () => undefined } }
  })
}

describe('租户管理页', () => {
  it('渲染租户列表并标记默认租户', async () => {
    const wrapper = mountPage()
    await flushPromises()

    expect(wrapper.text()).toContain('DEFAULT')
    expect(wrapper.text()).toContain('B 市财政局')
    expect(wrapper.text()).toContain('默认')
    // 默认租户不可停用
    const disableButtons = wrapper.findAll('button').filter((item) => item.text() === '停用')
    expect(disableButtons).toHaveLength(1)
  })

  it('新建租户校验必填项后提交', async () => {
    const wrapper = mountPage()
    await flushPromises()

    const createButton = wrapper.findAll('button').find((item) => item.text().includes('新建租户'))
    await createButton!.trigger('click')

    const saveButton = wrapper.findAll('button').find((item) => item.text().includes('保存'))
    await saveButton!.trigger('click')
    expect(feedback.warning).toHaveBeenCalled()
    expect(mocks.createTenant).not.toHaveBeenCalled()

    const inputs = wrapper.findAll('.modal input')
    await inputs[0].setValue('CITY_C')
    await inputs[1].setValue('C 市财政局')
    await saveButton!.trigger('click')
    await flushPromises()

    expect(mocks.createTenant).toHaveBeenCalledWith(
      expect.objectContaining({ tenantCode: 'CITY_C', tenantName: 'C 市财政局' })
    )
    expect(feedback.success).toHaveBeenCalled()
  })

  it('停用租户需二次确认后调用状态接口', async () => {
    const wrapper = mountPage()
    await flushPromises()

    const disableButton = wrapper.findAll('button').find((item) => item.text() === '停用')
    await disableButton!.trigger('click')
    await flushPromises()

    expect(feedback.confirm).toHaveBeenCalled()
    expect(mocks.changeTenantStatus).toHaveBeenCalledWith(2, 0)
  })
})
