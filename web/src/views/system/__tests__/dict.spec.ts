import { flushPromises, mount } from '@vue/test-utils'
import { beforeEach, describe, expect, it, vi } from 'vitest'

const mocks = vi.hoisted(() => ({
  fetchDictTypes: vi.fn(),
  fetchDictItems: vi.fn(),
  fetchDicts: vi.fn(),
  createDictType: vi.fn(),
  updateDictType: vi.fn(),
  deleteDictType: vi.fn(),
  createDictItem: vi.fn(),
  updateDictItem: vi.fn(),
  deleteDictItem: vi.fn()
}))

const feedback = vi.hoisted(() => ({
  success: vi.fn(),
  warning: vi.fn(),
  error: vi.fn(),
  confirm: vi.fn()
}))

vi.mock('@/api/system', () => mocks)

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

import DictPage from '@/views/system/dict.vue'

beforeEach(() => {
  vi.clearAllMocks()
  mocks.fetchDictTypes.mockResolvedValue([
    { id: 1, code: 'data_scope', name: '数据范围', status: 1 },
    { id: 2, code: 'menu_type', name: '菜单类型', status: 1 }
  ])
  mocks.fetchDictItems.mockResolvedValue([
    { id: 1, typeCode: 'data_scope', code: 'ALL', name: '全部数据', sort: 1, status: 1, remark: 'blue' },
    { id: 2, typeCode: 'data_scope', code: 'SELF', name: '仅本人', sort: 4, status: 0, remark: '' }
  ])
  mocks.fetchDicts.mockResolvedValue({
    dict_status: [
      { code: '1', name: '启用', remark: 'green' },
      { code: '0', name: '停用', remark: 'gray' }
    ]
  })
  feedback.confirm.mockResolvedValue('confirm')
})

function mountPage() {
  return mount(DictPage, {
    global: { directives: { perm: () => undefined } }
  })
}

describe('数据字典页', () => {
  it('默认选中首个分类并加载其字典项', async () => {
    const wrapper = mountPage()
    await flushPromises()

    expect(mocks.fetchDictItems).toHaveBeenCalledWith('data_scope')
    expect(wrapper.text()).toContain('数据范围')
    expect(wrapper.text()).toContain('全部数据')
    expect(wrapper.text()).toContain('仅本人')
    expect(wrapper.text()).toContain('停用')
  })

  it('切换分类会加载对应字典项', async () => {
    const wrapper = mountPage()
    await flushPromises()

    const typeItems = wrapper.findAll('.dict-type-item')
    await typeItems[1].trigger('click')
    await flushPromises()

    expect(mocks.fetchDictItems).toHaveBeenLastCalledWith('menu_type')
  })

  it('点击新建字典项打开弹窗且展示所属分类', async () => {
    const wrapper = mountPage()
    await flushPromises()

    const button = wrapper.findAll('button').find((item) => item.text().includes('新建字典项'))
    await button!.trigger('click')

    expect(wrapper.find('.modal-mask').exists()).toBe(true)
    expect(wrapper.text()).toContain('所属分类')
  })
})
