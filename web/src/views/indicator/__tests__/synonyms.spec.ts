import { flushPromises, mount } from '@vue/test-utils'
import { beforeEach, describe, expect, it, vi } from 'vitest'

const mocks = vi.hoisted(() => ({
  fetchSynonymPage: vi.fn(),
  fetchSynonymStats: vi.fn(),
  fetchAvailableIndicatorOptions: vi.fn(),
  createSynonym: vi.fn(),
  updateSynonym: vi.fn(),
  updateSynonymStatus: vi.fn(),
  deleteSynonym: vi.fn(),
  trialSynonym: vi.fn(),
  fetchDicts: vi.fn(),
  toast: vi.fn()
}))

vi.mock('@/api/indicator', () => ({
  fetchSynonymPage: mocks.fetchSynonymPage,
  fetchSynonymStats: mocks.fetchSynonymStats,
  fetchAvailableIndicatorOptions: mocks.fetchAvailableIndicatorOptions,
  createSynonym: mocks.createSynonym,
  updateSynonym: mocks.updateSynonym,
  updateSynonymStatus: mocks.updateSynonymStatus,
  deleteSynonym: mocks.deleteSynonym,
  trialSynonym: mocks.trialSynonym
}))
vi.mock('@/api/system', () => ({ fetchDicts: mocks.fetchDicts }))
vi.mock('@/utils/feedback', () => ({ toast: mocks.toast }))

import SynonymPage from '@/views/indicator/synonyms.vue'

const records = [
  {
    id: 1,
    indicatorId: 11,
    indicatorCode: 'IMPL-A04',
    indicatorName: '项目总投资',
    status: 'ENABLED',
    operator: '李晨霞（财政经办）',
    words: ['项目总投资', '总投资', '概算总投资', '总投资额', '工程总投资', '建设总投资']
  },
  {
    id: 2,
    indicatorId: 12,
    indicatorCode: 'FIN-B10',
    indicatorName: '本息覆盖倍数',
    status: 'DISABLED',
    operator: '张审核',
    words: ['本息覆盖倍数', '覆盖倍数', '本息覆盖倍率']
  }
]

beforeEach(() => {
  vi.clearAllMocks()
  mocks.fetchDicts.mockResolvedValue({
    indicator_synonym_status: [
      { code: 'ENABLED', name: '启用' },
      { code: 'DISABLED', name: '停用' }
    ]
  })
  mocks.fetchSynonymPage.mockResolvedValue({ total: 9, records })
  mocks.fetchSynonymStats.mockResolvedValue({ total: 9, enabled: 8, words: 31 })
  mocks.fetchAvailableIndicatorOptions.mockResolvedValue([
    { id: 13, code: 'IMPL-006', name: '项目收入描述', category: 'IMPL' }
  ])
  mocks.createSynonym.mockResolvedValue({})
  mocks.updateSynonym.mockResolvedValue({})
  mocks.updateSynonymStatus.mockResolvedValue({})
})

const mountPage = () => mount(SynonymPage, { global: { directives: { perm: () => undefined } } })

function findButton(wrapper: any, text: string) {
  const button = wrapper.findAll('button').find((item: any) => item.text().replace(/\s/g, '').includes(text))
  if (!button) {
    throw new Error(`button not found: ${text}`)
  }
  return button
}

describe('指标同义词库页', () => {
  it('展示词组、同义词标签与统计', async () => {
    const wrapper = mountPage()
    await flushPromises()

    expect(wrapper.text()).toContain('共 9 组')
    expect(wrapper.text()).toContain('启用 8 组 · 同义词 31 条')
    expect(wrapper.findAll('tbody tr')).toHaveLength(2)
    expect(wrapper.findAll('tbody tr')[0].findAll('.syn-chip')).toHaveLength(4)
    expect(wrapper.findAll('tbody tr')[0].text()).toContain('＋2')
    expect(wrapper.findAll('tbody tr')[0].text()).toContain('启用')
    expect(wrapper.findAll('tbody tr')[1].text()).toContain('停用')

    const operatorCell = wrapper.findAll('tbody tr')[0].findAll('td')[5]
    expect(operatorCell.text()).toBe('李晨霞')
    expect(operatorCell.text()).not.toContain('财政经办')
  })

  it('名称、编码、同义词条件分别传参，查询时回到第一页', async () => {
    const wrapper = mountPage()
    await flushPromises()

    const inputs = wrapper.findAll('.syn-filter-control')
    expect(inputs).toHaveLength(3)
    await inputs[0].setValue('项目总投资')
    await inputs[1].setValue('IMPL-003')
    await inputs[2].setValue('概算')

    await findButton(wrapper, '查询').trigger('click')
    await flushPromises()

    expect(mocks.fetchSynonymPage).toHaveBeenLastCalledWith(
      expect.objectContaining({
        pageNum: 1,
        indicatorName: '项目总投资',
        indicatorCode: 'IMPL-003',
        word: '概算'
      })
    )
  })

  it('重置清空独立查询条件并重新请求第一页', async () => {
    const wrapper = mountPage()
    await flushPromises()

    const inputs = wrapper.findAll('.syn-filter-control')
    await inputs[0].setValue('项目总投资')
    await inputs[1].setValue('IMPL-003')
    await inputs[2].setValue('概算')
    await wrapper.find('.syn-filter-status').setValue('ENABLED')

    await findButton(wrapper, '重置').trigger('click')
    await flushPromises()

    const calls = mocks.fetchSynonymPage.mock.calls
    const lastParams = calls[calls.length - 1]?.[0]
    expect(lastParams).toEqual(
      expect.objectContaining({
        pageNum: 1,
        indicatorName: undefined,
        indicatorCode: undefined,
        word: undefined,
        status: undefined
      })
    )
    expect((inputs[0].element as HTMLInputElement).value).toBe('')
    expect((inputs[1].element as HTMLInputElement).value).toBe('')
    expect((inputs[2].element as HTMLInputElement).value).toBe('')
  })

  it('新增词组录入同义词并保存', async () => {
    const wrapper = mountPage()
    await flushPromises()

    await findButton(wrapper, '新增词组').trigger('click')
    await flushPromises()

    const indicatorSelect = wrapper.find('.modal select')
    const optionValues = indicatorSelect.findAll('option').map((option) => option.element.value)
    expect(optionValues).toEqual(['13'])

    const wordInput = wrapper.find('.modal input[placeholder="输入同义词，回车添加"]')
    await wordInput.setValue('总投资额')
    await findButton(wrapper, '添加').trigger('click')
    await flushPromises()

    expect(wrapper.find('.syn-chipbox').text()).toContain('总投资额')

    await findButton(wrapper, '保存配置').trigger('click')
    await flushPromises()

    expect(mocks.fetchAvailableIndicatorOptions).toHaveBeenCalled()
    expect(mocks.createSynonym).toHaveBeenCalledWith(
      expect.objectContaining({ indicatorId: 13, words: ['总投资额'], status: 'ENABLED' })
    )
  })

  it('编辑时当前指标即使已在候选接口中被过滤，也会补回下拉并选中', async () => {
    const wrapper = mountPage()
    await flushPromises()

    const editAction = wrapper.findAll('tbody tr')[0]
      .findAll('.syn-ops a')
      .find((item: any) => item.text() === '编辑')
    await editAction!.trigger('click')
    await flushPromises()

    const select = wrapper.find('.modal select').element as HTMLSelectElement
    const options = wrapper.find('.modal select').findAll('option')
    expect(options.some((option) => option.text().includes('项目总投资（IMPL-A04）'))).toBe(true)
    expect(select.value).toBe('11')
  })

  it('没有可配置指标时提示且不打开新增弹窗', async () => {
    mocks.fetchAvailableIndicatorOptions.mockResolvedValue([])
    const wrapper = mountPage()
    await flushPromises()

    await findButton(wrapper, '新增词组').trigger('click')
    await flushPromises()

    expect(wrapper.find('.modal-mask').exists()).toBe(false)
    expect(mocks.toast).toHaveBeenCalledWith('所有指标均已配置同义词组', 'warn')
  })

  it('屏蔽同义词试算入口与弹窗', async () => {
    const wrapper = mountPage()
    await flushPromises()

    expect(wrapper.text()).not.toContain('同义词试算')
    expect(wrapper.text()).not.toContain('开始试算')
    expect(mocks.trialSynonym).not.toHaveBeenCalled()
  })

  it('列表停用操作调用状态接口', async () => {
    const wrapper = mountPage()
    await flushPromises()

    const firstRow = wrapper.findAll('tbody tr')[0]
    const toggle = firstRow.findAll('.syn-ops a').find((item: any) => item.text() === '停用')
    await toggle!.trigger('click')
    await flushPromises()

    expect(mocks.updateSynonymStatus).toHaveBeenCalledWith(1, 'DISABLED')
  })
})
