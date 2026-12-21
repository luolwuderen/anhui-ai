import { flushPromises, mount } from '@vue/test-utils'
import { beforeEach, describe, expect, it, vi } from 'vitest'

const mocks = vi.hoisted(() => ({
  fetchSynonymPage: vi.fn(),
  fetchSynonymStats: vi.fn(),
  fetchIndicatorOptions: vi.fn(),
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
  fetchIndicatorOptions: mocks.fetchIndicatorOptions,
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
    operator: '李晨霞',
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
  mocks.fetchIndicatorOptions.mockResolvedValue([
    { id: 11, code: 'IMPL-A04', name: '项目总投资', category: 'IMPL' },
    { id: 12, code: 'FIN-B10', name: '本息覆盖倍数', category: 'FIN' }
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
  })

  it('按关键字搜索回到首页并请求后端', async () => {
    const wrapper = mountPage()
    await flushPromises()

    await wrapper.find('input.search').setValue('总投资')
    await flushPromises()

    expect(mocks.fetchSynonymPage).toHaveBeenLastCalledWith(
      expect.objectContaining({ pageNum: 1, keyword: '总投资' })
    )
  })

  it('新增词组录入同义词并保存', async () => {
    const wrapper = mountPage()
    await flushPromises()

    await findButton(wrapper, '新增词组').trigger('click')
    const wordInput = wrapper.find('.modal input[placeholder="输入同义词，回车添加"]')
    await wordInput.setValue('总投资额')
    await findButton(wrapper, '添加').trigger('click')
    await flushPromises()

    expect(wrapper.find('.syn-chipbox').text()).toContain('总投资额')

    await findButton(wrapper, '保存配置').trigger('click')
    await flushPromises()

    expect(mocks.createSynonym).toHaveBeenCalledWith(
      expect.objectContaining({ indicatorId: 11, words: ['总投资额'], status: 'ENABLED' })
    )
  })

  it('同义词试算命中词组并展示归一结果', async () => {
    mocks.trialSynonym.mockResolvedValue({
      normalized: '本项目概算总投资401,328.44万元，本息覆盖倍数1.61。',
      matched: true,
      message: '已归一 2 个指标，可直接用于跨文档比对。',
      hits: [
        { word: '概算总投资', indicatorName: '项目总投资', indicatorCode: 'IMPL-A04', position: 4 },
        { word: '本息覆盖倍数', indicatorName: '本息覆盖倍数', indicatorCode: 'FIN-B10', position: 20 }
      ]
    })
    const wrapper = mountPage()
    await flushPromises()

    await findButton(wrapper, '同义词试算').trigger('click')
    await wrapper.find('.modal textarea').setValue('本项目概算总投资 401,328.44 万元，本息覆盖倍数 1.61。')
    await findButton(wrapper, '开始试算').trigger('click')
    await flushPromises()

    expect(mocks.trialSynonym).toHaveBeenCalled()
    expect(wrapper.find('.modal').text()).toContain('概算总投资')
    expect(wrapper.find('.modal').text()).toContain('IMPL-A04')
    expect(wrapper.find('.modal').text()).toContain('已归一 2 个指标')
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
