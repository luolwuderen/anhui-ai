import { beforeEach, describe, expect, it, vi } from 'vitest'
import { flushPromises, mount } from '@vue/test-utils'

const mocks = vi.hoisted(() => ({
  fetchKbLibs: vi.fn(),
  fetchRagEvalBoard: vi.fn(),
  fetchRagEvalCompare: vi.fn(),
  toast: vi.fn()
}))

vi.mock('@/api/kb', () => ({
  fetchKbLibs: mocks.fetchKbLibs
}))

vi.mock('@/api/ai', () => ({
  fetchRagEvalBoard: mocks.fetchRagEvalBoard,
  fetchRagEvalCompare: mocks.fetchRagEvalCompare
}))

vi.mock('@/utils/feedback', () => ({ toast: mocks.toast }))

import EvalBoard from '@/views/ai/evalBoard.vue'

const latest = {
  id: 3,
  batchNo: 'RAG-20261214123000003',
  createTime: '2026-12-14T12:30:00',
  libId: null,
  libName: '全部知识库',
  topK: 5,
  caseTotal: 2,
  hitCount: 1,
  missCount: 1,
  hitRate: 0.5,
  recallRate: 0.75,
  citationAccuracy: 1,
  citationCaseCount: 1,
  retrievalMethod: 'HYBRID',
  retrievalMethodName: '混合检索',
  avgLatencyMs: 12
}

const older = {
  ...latest,
  id: 2,
  batchNo: 'RAG-20261214120000002',
  createTime: '2026-12-14T12:00:00',
  caseTotal: 2,
  hitCount: 2,
  hitRate: 1,
  recallRate: 0.85,
  citationAccuracy: null,
  citationCaseCount: 0,
  avgLatencyMs: 18
}

const board = {
  limit: 20,
  generatedAt: '2026-12-14 12:30:10',
  latest,
  trend: [older, latest],
  byLib: [
    {
      key: 'ALL',
      name: '全部知识库',
      batchCount: 2,
      caseTotal: 4,
      hitCount: 3,
      hitRate: 0.75,
      recallRate: 0.8,
      citationAccuracy: 1,
      citationBatchCount: 1,
      avgLatencyMs: 15
    }
  ],
  byMethod: [
    {
      key: 'HYBRID',
      name: '混合检索',
      batchCount: 2,
      caseTotal: 4,
      hitCount: 3,
      hitRate: 0.75,
      recallRate: 0.8,
      citationAccuracy: 1,
      citationBatchCount: 1,
      avgLatencyMs: 15
    }
  ]
}

const compare = {
  base: older,
  target: latest,
  delta: {
    hitRate: -0.1,
    recallRate: 0.05,
    citationAccuracy: null,
    avgLatencyMs: 4,
    caseTotal: 0
  },
  counts: {
    common: 2,
    newlyHit: 1,
    newlyMiss: 1,
    improved: 0,
    declined: 0,
    stillMiss: 0,
    same: 0,
    onlyInBase: 0,
    onlyInTarget: 0
  },
  warnings: ['两次批次的召回条数不同，指标不可直接比较'],
  items: [
    {
      question: '新增未命中题',
      baseHit: 1,
      targetHit: 0,
      baseRecall: 1,
      targetRecall: 1,
      change: 'NEWLY_MISS'
    },
    {
      question: '新增命中题',
      baseHit: 0,
      targetHit: 1,
      baseRecall: 0,
      targetRecall: 1,
      change: 'NEWLY_HIT'
    }
  ]
}

beforeEach(() => {
  vi.clearAllMocks()
  mocks.fetchKbLibs.mockResolvedValue([{ id: 1, name: '专项债券政策法规库' }])
  mocks.fetchRagEvalBoard.mockResolvedValue(board)
  mocks.fetchRagEvalCompare.mockResolvedValue(compare)
})

const mountPage = () => mount(EvalBoard)

function buttonByText(wrapper: ReturnType<typeof mountPage>, text: string) {
  return wrapper.findAll('button').find((btn) => btn.text().includes(text))
}

describe('RAG 评测看板', () => {
  it('加载最近批次指标、趋势与维度聚合', async () => {
    const wrapper = mountPage()
    await flushPromises()

    expect(mocks.fetchRagEvalBoard).toHaveBeenCalledWith({ limit: 20, libId: undefined })
    expect(wrapper.text()).toContain('RAG-20261214123000003')
    expect(wrapper.text()).toContain('50.0%')
    expect(wrapper.text()).toContain('75.0%')
    expect(wrapper.text()).toContain('100.0%')
    expect(wrapper.text()).toContain('混合检索')
    expect(wrapper.text()).toContain('全部知识库')
    expect(wrapper.text()).toContain('命中率')
    expect(wrapper.find('.eb-chart').exists()).toBe(true)
  })

  it('无批次时展示空态，不渲染趋势图', async () => {
    mocks.fetchRagEvalBoard.mockResolvedValue({
      limit: 20,
      latest: null,
      trend: [],
      byLib: [],
      byMethod: []
    })

    const wrapper = mountPage()
    await flushPromises()

    expect(wrapper.find('.eb-chart').exists()).toBe(false)
    expect(wrapper.text()).toContain('暂无评测批次')
    expect(wrapper.text()).toContain('选择两个批次后可查看指标差与逐题变化')
  })

  it('切换检索范围与窗口后重新加载看板', async () => {
    const wrapper = mountPage()
    await flushPromises()

    const selects = wrapper.findAll('select')
    await selects[0].setValue('1')
    await flushPromises()
    expect(mocks.fetchRagEvalBoard).toHaveBeenLastCalledWith({ limit: 20, libId: 1 })

    await wrapper.findAll('select')[1].setValue('10')
    await flushPromises()
    expect(mocks.fetchRagEvalBoard).toHaveBeenLastCalledWith({ limit: 10, libId: 1 })
  })

  it('选择两个批次后对比指标差、提示与逐题变化', async () => {
    const wrapper = mountPage()
    await flushPromises()

    const selects = wrapper.findAll('select')
    await selects[2].setValue(2)
    await selects[3].setValue(3)
    await buttonByText(wrapper, '开始对比')!.trigger('click')
    await flushPromises()

    expect(mocks.fetchRagEvalCompare).toHaveBeenCalledWith({ baseId: 2, targetId: 3 })
    expect(wrapper.text()).toContain('-10.0pp')
    expect(wrapper.text()).toContain('+5.0pp')
    expect(wrapper.text()).toContain('两次批次的召回条数不同')
    expect(wrapper.text()).toContain('新增未命中 1')
    expect(wrapper.text()).toContain('新增命中题')
    expect(wrapper.text()).toContain('新增未命中题')
  })

  it('同批次对比时提示且不调用接口', async () => {
    const wrapper = mountPage()
    await flushPromises()

    const selects = wrapper.findAll('select')
    await selects[2].setValue(2)
    await selects[3].setValue(2)
    await buttonByText(wrapper, '开始对比')!.trigger('click')
    await flushPromises()

    expect(mocks.toast).toHaveBeenCalledWith('请选择不同的批次进行对比', 'warn')
    expect(mocks.fetchRagEvalCompare).not.toHaveBeenCalled()
  })

  it('按变化类型筛选逐题明细', async () => {
    const wrapper = mountPage()
    await flushPromises()

    const selects = wrapper.findAll('select')
    await selects[2].setValue(2)
    await selects[3].setValue(3)
    await buttonByText(wrapper, '开始对比')!.trigger('click')
    await flushPromises()

    const filter = wrapper.findAll('select')[4]
    await filter.setValue('NEWLY_HIT')
    await flushPromises()

    expect(wrapper.text()).toContain('新增命中题')
    expect(wrapper.text()).not.toContain('新增未命中题')
  })
})
