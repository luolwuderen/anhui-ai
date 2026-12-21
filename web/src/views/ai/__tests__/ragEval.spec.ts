import { beforeEach, describe, expect, it, vi } from 'vitest'
import { flushPromises, mount } from '@vue/test-utils'

const mocks = vi.hoisted(() => ({
  fetchKbLibs: vi.fn(),
  fetchKbDocs: vi.fn(),
  fetchDicts: vi.fn(),
  fetchRagEvalCases: vi.fn(),
  saveRagEvalCase: vi.fn(),
  deleteRagEvalCase: vi.fn(),
  runRagEval: vi.fn(),
  fetchRagEvalBatches: vi.fn(),
  fetchRagEvalDetails: vi.fn(),
  exportRagEvalBatch: vi.fn(),
  toast: vi.fn()
}))

vi.mock('@/api/kb', () => ({
  fetchKbLibs: mocks.fetchKbLibs,
  fetchKbDocs: mocks.fetchKbDocs
}))

vi.mock('@/api/system', () => ({
  fetchDicts: mocks.fetchDicts
}))

vi.mock('@/api/ai', () => ({
  fetchRagEvalCases: mocks.fetchRagEvalCases,
  saveRagEvalCase: mocks.saveRagEvalCase,
  deleteRagEvalCase: mocks.deleteRagEvalCase,
  runRagEval: mocks.runRagEval,
  fetchRagEvalBatches: mocks.fetchRagEvalBatches,
  fetchRagEvalDetails: mocks.fetchRagEvalDetails,
  exportRagEvalBatch: mocks.exportRagEvalBatch
}))

vi.mock('@/utils/feedback', () => ({ toast: mocks.toast }))

import RagEval from '@/views/ai/ragEval.vue'

const libs = [{ id: 1, name: '专项债券政策法规库' }]
const docs = [{ id: 2, libId: 1, docName: '地方政府专项债券资金管理办法.pdf' }]
const cases = [
  {
    id: 1,
    question: '专项债券资金使用范围包括哪些',
    expectedKeywords: '项目资本金|公益性项目',
    libId: 1,
    libName: '专项债券政策法规库',
    expectedDocId: 2,
    expectedDocName: '地方政府专项债券资金管理办法.pdf',
    topK: 5,
    status: 'ENABLED',
    remark: '政策口径题'
  }
]
const batches = [
  {
    id: 9,
    batchNo: 'RAG-20261214120000123',
    createTime: '2026-12-14T12:00:00',
    libId: null,
    topK: 5,
    caseTotal: 2,
    hitCount: 1,
    missCount: 1,
    hitRate: 0.5,
    recallRate: 0.75,
    citationAccuracy: 1,
    citationCaseCount: 1,
    retrievalMethod: 'HYBRID',
    avgLatencyMs: 12
  }
]
const details = [
  {
    id: 11,
    question: '专项债券资金使用范围包括哪些',
    expectedKeywords: '项目资本金|公益性项目',
    hit: 1,
    hitKeywords: 2,
    keywordTotal: 2,
    recallRate: 1,
    citationOk: 1,
    citedCount: 3,
    expectedCited: 3,
    topDocName: '地方政府专项债券资金管理办法.pdf',
    topSection: '第三章 资金使用',
    topScore: 0.9102,
    latencyMs: 10
  }
]

beforeEach(() => {
  vi.clearAllMocks()
  mocks.fetchKbLibs.mockResolvedValue(libs)
  mocks.fetchKbDocs.mockResolvedValue(docs)
  mocks.fetchDicts.mockResolvedValue({
    rag_eval_case_status: [
      { code: 'ENABLED', name: '启用' },
      { code: 'DISABLED', name: '停用' }
    ]
  })
  mocks.fetchRagEvalCases.mockResolvedValue(cases)
  mocks.fetchRagEvalBatches.mockResolvedValue(batches)
  mocks.fetchRagEvalDetails.mockResolvedValue(details)
  mocks.saveRagEvalCase.mockResolvedValue({})
  mocks.deleteRagEvalCase.mockResolvedValue({})
  mocks.runRagEval.mockResolvedValue(batches[0])
  mocks.exportRagEvalBatch.mockResolvedValue(new Blob(['csv']))
})

const mountPage = () => mount(RagEval, { global: { directives: { perm: () => undefined } } })

function buttonByText(wrapper: ReturnType<typeof mountPage>, text: string) {
  return wrapper.findAll('button').find((btn) => btn.text().includes(text))
}

describe('RAG 评测页', () => {
  it('加载问题集、批次与最近一次指标', async () => {
    const wrapper = mountPage()
    await flushPromises()

    expect(wrapper.text()).toContain('专项债券资金使用范围包括哪些')
    expect(wrapper.text()).toContain('项目资本金|公益性项目')
    expect(wrapper.text()).toContain('地方政府专项债券资金管理办法.pdf')
    expect(wrapper.text()).toContain('RAG-20261214120000123')
    expect(wrapper.text()).toContain('50.0%')
    expect(wrapper.text()).toContain('75.0%')
    expect(wrapper.text()).toContain('100.0%')
    expect(wrapper.text()).toContain('HYBRID')
    expect(mocks.fetchRagEvalCases).toHaveBeenCalledWith({ status: undefined })
    expect(mocks.fetchDicts).toHaveBeenCalledWith(['rag_eval_case_status'])
  })

  it('问题集与批次为空时展示空态提示', async () => {
    mocks.fetchRagEvalCases.mockResolvedValue([])
    mocks.fetchRagEvalBatches.mockResolvedValue([])

    const wrapper = mountPage()
    await flushPromises()

    expect(wrapper.text()).toContain('尚未配置评测问题')
    expect(wrapper.text()).toContain('暂无评测批次')
    expect(wrapper.text()).toContain('—')
  })

  it('新增问题未填写问题时提示且不调用保存接口', async () => {
    const wrapper = mountPage()
    await flushPromises()

    await buttonByText(wrapper, '新增问题')!.trigger('click')
    await flushPromises()
    await buttonByText(wrapper, '保存')!.trigger('click')
    await flushPromises()

    expect(mocks.toast).toHaveBeenCalledWith('请输入评测问题', 'warn')
    expect(mocks.saveRagEvalCase).not.toHaveBeenCalled()
  })

  it('新增问题填写完整后按状态与要点调用保存接口', async () => {
    const wrapper = mountPage()
    await flushPromises()

    await buttonByText(wrapper, '新增问题')!.trigger('click')
    await flushPromises()
    const textareas = wrapper.findAll('textarea')
    await textareas[0].setValue('专项债券项目收益如何测算')
    await wrapper.findAll('input')[0].setValue('覆盖倍数|收益测算')
    await buttonByText(wrapper, '保存')!.trigger('click')
    await flushPromises()

    expect(mocks.saveRagEvalCase).toHaveBeenCalledWith(
      expect.objectContaining({
        question: '专项债券项目收益如何测算',
        expectedKeywords: '覆盖倍数|收益测算',
        topK: 5,
        status: 'ENABLED'
      }),
      undefined
    )
    expect(mocks.toast).toHaveBeenCalledWith('评测问题已新增')
  })

  it('执行评测按当前范围调用接口并提示指标', async () => {
    const wrapper = mountPage()
    await flushPromises()

    await buttonByText(wrapper, '执行评测')!.trigger('click')
    await flushPromises()

    expect(mocks.runRagEval).toHaveBeenCalledWith({ libId: undefined, topK: 5 })
    expect(mocks.toast).toHaveBeenCalledWith(
      '评测完成：命中率 50.0% · 召回率 75.0% · 引用准确率 100.0%'
    )
  })

  it('查看批次明细与导出 CSV', async () => {
    globalThis.URL.createObjectURL = vi.fn(() => 'blob:rag')
    globalThis.URL.revokeObjectURL = vi.fn()
    HTMLAnchorElement.prototype.click = vi.fn()

    const wrapper = mountPage()
    await flushPromises()

    const detailLink = wrapper.findAll('a').find((link) => link.text() === '明细')
    await detailLink!.trigger('click')
    await flushPromises()

    expect(mocks.fetchRagEvalDetails).toHaveBeenCalledWith(9)
    expect(wrapper.text()).toContain('第三章 资金使用')
    expect(wrapper.text()).toContain('2 / 2')

    const exportLink = wrapper.findAll('a').find((link) => link.text() === '导出')
    await exportLink!.trigger('click')
    await flushPromises()

    expect(mocks.exportRagEvalBatch).toHaveBeenCalledWith(9)
    expect(mocks.toast).toHaveBeenCalledWith('评测明细已导出')
  })
})
