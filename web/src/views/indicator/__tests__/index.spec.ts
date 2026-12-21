import { flushPromises, mount } from '@vue/test-utils'
import { beforeEach, describe, expect, it, vi } from 'vitest'

const mocks = vi.hoisted(() => ({
  fetchIndicatorTree: vi.fn(),
  fetchIndicator: vi.fn(),
  createIndicator: vi.fn(),
  updateIndicator: vi.fn(),
  updateIndicatorStatus: vi.fn(),
  moveIndicator: vi.fn(),
  deleteIndicator: vi.fn(),
  previewIndicatorImport: vi.fn(),
  confirmIndicatorImport: vi.fn(),
  testIndicator: vi.fn(),
  fetchEvaluationReport: vi.fn(),
  runEvaluation: vi.fn(),
  fetchDicts: vi.fn(),
  toast: vi.fn()
}))

vi.mock('@/api/indicator', () => ({
  fetchIndicatorTree: mocks.fetchIndicatorTree,
  fetchIndicator: mocks.fetchIndicator,
  createIndicator: mocks.createIndicator,
  updateIndicator: mocks.updateIndicator,
  updateIndicatorStatus: mocks.updateIndicatorStatus,
  moveIndicator: mocks.moveIndicator,
  deleteIndicator: mocks.deleteIndicator,
  previewIndicatorImport: mocks.previewIndicatorImport,
  confirmIndicatorImport: mocks.confirmIndicatorImport,
  testIndicator: mocks.testIndicator,
  fetchEvaluationReport: mocks.fetchEvaluationReport,
  runEvaluation: mocks.runEvaluation
}))
vi.mock('@/api/system', () => ({ fetchDicts: mocks.fetchDicts }))
vi.mock('@/utils/feedback', () => ({ toast: mocks.toast }))

import IndicatorPage from '@/views/indicator/index.vue'

const groups = [
  {
    id: 1,
    category: 'IMPL',
    code: 'IMPL',
    name: '实施方案指标',
    items: [
      {
        id: 11,
        code: 'IMPL-A01',
        name: '项目名称',
        status: 'ENABLED',
        extractMode: 'LLM',
        fragmentMode: 'KB',
        apiKeyType: '按所选模型服务配置',
        promptExtract: '基于片段提取项目名称',
        updateTime: '2026-11-15T14:08:00',
        updatedBy: '李晨霞',
        docName: '《实施方案》'
      },
      {
        id: 12,
        code: 'IMPL-A07',
        name: '项目收入描述',
        status: 'DRAFT',
        extractMode: 'LLM',
        fragmentMode: 'LONG_TEXT',
        updateTime: '2026-11-14T10:00:00',
        updatedBy: '王工',
        docName: '《实施方案》'
      }
    ]
  },
  {
    id: 2,
    category: 'FIN',
    code: 'FIN',
    name: '财评报告指标',
    items: [
      {
        id: 21,
        code: 'FIN-B10',
        name: '本息覆盖倍数',
        status: 'DISABLED',
        extractMode: 'LLM',
        fragmentMode: 'KB',
        updateTime: '2026-11-13T09:00:00',
        updatedBy: '张审核',
        docName: '《财务评价报告》'
      }
    ]
  }
]

const tree = { groups, total: 3, hit: 3, enabled: 1, disabled: 1, draft: 1 }
const detail = groups[0].items[0]

beforeEach(() => {
  vi.clearAllMocks()
  mocks.fetchDicts.mockResolvedValue({
    indicator_extract_mode: [
      { code: 'LLM', name: '大模型提取' },
      { code: 'SQL', name: 'SQL提取' }
    ],
    indicator_status: [
      { code: 'ENABLED', name: '启用' },
      { code: 'DISABLED', name: '停用' },
      { code: 'DRAFT', name: '草稿' }
    ],
    indicator_fragment_mode: [
      { code: 'KB', name: '知识库检索' },
      { code: 'LONG_TEXT', name: '长文本检索' },
      { code: 'SEAL', name: '印章识别' }
    ]
  })
  mocks.fetchIndicatorTree.mockResolvedValue(tree)
  mocks.fetchIndicator.mockResolvedValue(detail)
  mocks.updateIndicator.mockResolvedValue(detail)
  mocks.updateIndicatorStatus.mockResolvedValue({ ...detail, status: 'DISABLED' })
  mocks.createIndicator.mockResolvedValue({ id: 99, level: 2, code: 'IMPL-A09', name: '绩效目标表规范性' })
  mocks.testIndicator.mockResolvedValue({
    mode: 'KB',
    value: '45,300',
    unit: '万元',
    confidence: 0.96,
    sourceDoc: '《实施方案》',
    sourcePage: 12,
    sourceFragment: '本项目总投资 45,300 万元。',
    elapsedMs: 320
  })
  mocks.fetchEvaluationReport.mockResolvedValue({
    batchNo: 'EVAL-20261201',
    indicatorCount: 2,
    accuracy: 0.925,
    missRate: 0.075,
    records: [
      {
        id: 1,
        indicatorCode: 'IMPL-A04',
        indicatorName: '项目总投资',
        sampleTotal: 20,
        hitCount: 19,
        missCount: 1,
        accuracy: 0.95,
        missRate: 0.05
      },
      {
        id: 2,
        indicatorCode: 'FIN-B10',
        indicatorName: '本息覆盖倍数',
        sampleTotal: 20,
        hitCount: 18,
        missCount: 2,
        accuracy: 0.9,
        missRate: 0.1
      }
    ]
  })
  mocks.runEvaluation.mockResolvedValue({
    batchNo: 'EVAL-20261202',
    indicatorCount: 2,
    accuracy: 0.94,
    missRate: 0.06,
    records: []
  })
})

const mountPage = () => mount(IndicatorPage, { global: { directives: { perm: () => undefined } } })

function findButton(wrapper: any, text: string) {
  const button = wrapper.findAll('button').find((item: any) => item.text().replace(/\s/g, '').includes(text))
  if (!button) {
    throw new Error(`button not found: ${text}`)
  }
  return button
}

describe('指标库维护页', () => {
  it('渲染分类树、统计并默认选中首个指标', async () => {
    const wrapper = mountPage()
    await flushPromises()

    expect(wrapper.findAll('.tree-node.l1')).toHaveLength(2)
    expect(wrapper.findAll('.tree-node.l2')).toHaveLength(3)
    expect(wrapper.find('.tree-node.l2.sel').text()).toContain('项目名称')
    expect(wrapper.text()).toContain('共 3 个末级指标')
    expect(wrapper.text()).toContain('启用 1')
    expect(wrapper.text()).toContain('停用 1')
    expect(wrapper.text()).toContain('草稿 1')
    expect((wrapper.find('.field input').element as HTMLInputElement).value).toBe('IMPL-A01')
  })

  it('模糊查询按关键字与分类请求后端', async () => {
    const wrapper = mountPage()
    await flushPromises()

    const search = wrapper.find('input.search')
    await search.setValue('收入')
    await flushPromises()

    expect(mocks.fetchIndicatorTree).toHaveBeenLastCalledWith({ category: undefined, keyword: '收入' })
  })

  it('保存配置提交当前指标表单', async () => {
    const wrapper = mountPage()
    await flushPromises()

    await findButton(wrapper, '保存配置').trigger('click')
    await flushPromises()

    expect(mocks.updateIndicator).toHaveBeenCalledWith(
      11,
      expect.objectContaining({
        code: 'IMPL-A01',
        name: '项目名称',
        extractMode: 'LLM',
        status: 'ENABLED'
      })
    )
    expect(mocks.fetchIndicator).toHaveBeenCalledWith(11)
  })

  it('启用停用调用状态接口并刷新', async () => {
    const wrapper = mountPage()
    await flushPromises()

    await findButton(wrapper, '停用').trigger('click')
    await flushPromises()

    expect(mocks.updateIndicatorStatus).toHaveBeenCalledWith(11, 'DISABLED')
    expect(mocks.fetchIndicator).toHaveBeenCalledWith(11)
    expect(mocks.toast).toHaveBeenCalledWith('指标「项目名称」已停用')
  })

  it('试提取展示指标值、置信度与原文片段', async () => {
    const wrapper = mountPage()
    await flushPromises()

    await findButton(wrapper, '试提取').trigger('click')
    await flushPromises()
    await findButton(wrapper, '开始试提取').trigger('click')
    await flushPromises()

    expect(mocks.testIndicator).toHaveBeenCalledWith(11, expect.objectContaining({ projectCode: '3401002026001' }))
    expect(wrapper.find('.modal').text()).toContain('45,300')
    expect(wrapper.find('.modal').text()).toContain('0.96')
    expect(wrapper.find('.modal').text()).toContain('本项目总投资 45,300 万元')
  })

  it('新增指标按草稿状态提交', async () => {
    const wrapper = mountPage()
    await flushPromises()

    await findButton(wrapper, '新增指标').trigger('click')
    const nameInput = wrapper.find('.modal input[placeholder="如：绩效目标表规范性"]')
    await nameInput.setValue('绩效目标表规范性')
    await wrapper.find('.modal-foot .btn.primary').trigger('click')
    await flushPromises()

    expect(mocks.createIndicator).toHaveBeenCalledWith(
      expect.objectContaining({ level: 2, name: '绩效目标表规范性', status: 'DRAFT' })
    )
  })

  it('导入先解析预览再确认入库', async () => {
    mocks.previewIndicatorImport.mockResolvedValue({
      total: 2,
      okCount: 1,
      skipCount: 1,
      rows: [
        { rowNo: 1, category: '实施方案指标', name: '绩效目标表完整性', preCode: 'IMPL-A09', status: 'OK', reason: '可导入（草稿）' },
        { rowNo: 2, category: '财评报告指标', name: '项目总投资', preCode: '', status: 'SKIP', reason: '与现有指标重名' }
      ]
    })
    mocks.confirmIndicatorImport.mockResolvedValue(1)
    const wrapper = mountPage()
    await flushPromises()

    await findButton(wrapper, '导入').trigger('click')
    const fileInput = wrapper.find('.imp-file input[type="file"]')
    Object.defineProperty(fileInput.element, 'files', {
      value: [new File(['demo'], '指标导入模板.xlsx')],
      configurable: true
    })
    await fileInput.trigger('change')
    await findButton(wrapper, '解析预览').trigger('click')
    await flushPromises()

    expect(wrapper.text()).toContain('IMPL-A09')
    expect(wrapper.text()).toContain('与现有指标重名')

    await findButton(wrapper, '确认导入').trigger('click')
    await flushPromises()

    expect(mocks.confirmIndicatorImport).toHaveBeenCalledWith(expect.arrayContaining([
      expect.objectContaining({ name: '绩效目标表完整性', status: 'OK' })
    ]))
  })

  it('打开评测报告并支持重新评测', async () => {
    const wrapper = mountPage()
    await flushPromises()

    const link = wrapper.findAll('a').find((item: any) => item.text() === '评测报告')
    await link!.trigger('click')
    await flushPromises()

    expect(mocks.fetchEvaluationReport).toHaveBeenCalled()
    expect(wrapper.find('.modal').text()).toContain('EVAL-20261201')
    expect(wrapper.find('.modal').text()).toContain('92.50%')
    expect(wrapper.find('.modal').text()).toContain('IMPL-A04')

    await findButton(wrapper, '重新评测').trigger('click')
    await flushPromises()

    expect(mocks.runEvaluation).toHaveBeenCalled()
    expect(wrapper.find('.modal').text()).toContain('EVAL-20261202')
  })
})
