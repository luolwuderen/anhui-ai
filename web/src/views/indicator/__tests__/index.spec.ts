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
  downloadIndicatorTemplate: vi.fn(),
  previewIndicatorImport: vi.fn(),
  confirmIndicatorImport: vi.fn(),
  testIndicator: vi.fn(),
  testIndicatorFile: vi.fn(),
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
  downloadIndicatorTemplate: mocks.downloadIndicatorTemplate,
  previewIndicatorImport: mocks.previewIndicatorImport,
  confirmIndicatorImport: mocks.confirmIndicatorImport,
  testIndicator: mocks.testIndicator,
  testIndicatorFile: mocks.testIndicatorFile,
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
  localStorage.clear()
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
  mocks.testIndicatorFile.mockResolvedValue({
    mode: 'LLM',
    value: '本地材料提取值',
    confidence: 0.91,
    sourceDoc: '本地实施方案.txt',
    sourceFragment: '项目名称：本地材料提取值',
    message: '本地上传材料已解析 18 字；试提取不写入正式指标值',
    elapsedMs: 210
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
  mocks.downloadIndicatorTemplate.mockResolvedValue(new Blob(['template'], {
    type: 'application/vnd.openxmlformats-officedocument.spreadsheetml.sheet'
  }))
  Object.defineProperty(globalThis.URL, 'createObjectURL', {
    writable: true,
    value: vi.fn(() => 'blob:indicator-template')
  })
  Object.defineProperty(globalThis.URL, 'revokeObjectURL', {
    writable: true,
    value: vi.fn()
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
    expect(wrapper.find('.indicator-tree-list').exists()).toBe(true)
    expect(wrapper.find('.tree-root-node').exists()).toBe(false)
    expect(wrapper.find('.rule-batch-entry').exists()).toBe(false)
    expect(wrapper.findAll('.tree-resizer')).toHaveLength(1)
    expect(wrapper.find('select').text()).toContain('全部分类')
    expect(wrapper.text()).toContain('共 3 个末级指标')
    expect(wrapper.text()).toContain('启用 1')
    expect(wrapper.text()).toContain('停用 1')
    expect(wrapper.text()).toContain('草稿 1')
    const codeInput = wrapper.find('.field input')
    expect((codeInput.element as HTMLInputElement).value).toBe('IMPL-A01')
    expect(codeInput.attributes('disabled')).toBeDefined()
  })

  it('指标分类树右边界可拖拽调整宽度并记忆', async () => {
    const wrapper = mountPage()
    await flushPromises()

    const split = wrapper.find('.indicator-split')
    const resizer = wrapper.find('.tree-resizer')
    expect(split.attributes('style')).toContain('312px')
    expect(resizer.attributes('aria-label')).toContain('指标分类树宽度')

    resizer.element.dispatchEvent(new MouseEvent('mousedown', { bubbles: true, clientX: 300 }))
    window.dispatchEvent(new MouseEvent('mousemove', { clientX: 388 }))
    await wrapper.vm.$nextTick()

    expect(split.attributes('style')).toContain('400px')
    expect(document.body.classList.contains('indicator-tree-resizing')).toBe(true)

    window.dispatchEvent(new MouseEvent('mouseup'))
    await wrapper.vm.$nextTick()

    expect(localStorage.getItem('indicator-definition.tree-width')).toBe('400')
    expect(document.body.classList.contains('indicator-tree-resizing')).toBe(false)
  })

  it('指标分类树宽度限制在允许区间，并支持键盘微调', async () => {
    localStorage.setItem('indicator-definition.tree-width', '240')
    const wrapper = mountPage()
    await flushPromises()

    const split = wrapper.find('.indicator-split')
    const resizer = wrapper.find('.tree-resizer')
    expect(split.attributes('style')).toContain('260px')

    await resizer.trigger('keydown', { key: 'ArrowRight' })
    expect(split.attributes('style')).toContain('276px')
    expect(localStorage.getItem('indicator-definition.tree-width')).toBe('276')

    resizer.element.dispatchEvent(new MouseEvent('mousedown', { bubbles: true, clientX: 0 }))
    window.dispatchEvent(new MouseEvent('mousemove', { clientX: 5000 }))
    await wrapper.vm.$nextTick()
    window.dispatchEvent(new MouseEvent('mouseup'))
    await wrapper.vm.$nextTick()

    expect(split.attributes('style')).toContain('560px')
  })

  it('SQL 提取配置只展示 SQL 取数语句，不再展示指标字段输入', async () => {
    const wrapper = mountPage()
    await flushPromises()

    const extractField = wrapper.findAll('.field').find((field) =>
      field.find('label').text().includes('提取方式')
    )
    expect(extractField).toBeTruthy()
    await extractField!.find('select').setValue('SQL')
    await flushPromises()

    const labels = wrapper.findAll('label').map((label) => label.text())
    expect(labels.some((text) => text.includes('指标字段'))).toBe(false)
    const sqlField = wrapper.findAll('.field').find((field) =>
      field.find('label').text().includes('SQL 取数语句')
    )
    expect(sqlField).toBeTruthy()
    expect(sqlField!.find('input').exists()).toBe(true)
  })

  it('一级分类删除入口：非空分类提示先清空，不调删除接口', async () => {
    const wrapper = mountPage()
    await flushPromises()

    const deleteAction = wrapper.findAll('.cat-del')[0]
    expect(deleteAction.exists()).toBe(true)
    expect(deleteAction.text()).toBe('×')
    expect(deleteAction.attributes('aria-label')).toContain('不可删除')
    await deleteAction.trigger('click')
    await flushPromises()

    expect(mocks.toast).toHaveBeenCalledWith(
      expect.stringContaining('仍有指标'),
      'warn'
    )
    expect(wrapper.find('.modal-mask').exists()).toBe(false)
    expect(mocks.deleteIndicator).not.toHaveBeenCalled()
  })

  it('空的一级分类确认后调用删除接口', async () => {
    const emptyGroup = {
      id: 99,
      category: 'CUS99',
      code: 'CUS99',
      name: '待删除分类',
      items: []
    }
    mocks.fetchIndicatorTree.mockResolvedValueOnce({
      ...tree,
      groups: [...groups, emptyGroup]
    })
    mocks.deleteIndicator.mockResolvedValueOnce(undefined)

    const wrapper = mountPage()
    await flushPromises()

    const categoryNode = wrapper.findAll('.tree-node.l1').find((node) => node.text().includes('待删除分类'))
    expect(categoryNode).toBeTruthy()
    await categoryNode!.find('.cat-del').trigger('click')
    await flushPromises()

    const modal = wrapper.find('.modal-mask')
    expect(modal.text()).toContain('删除指标分类')
    expect(modal.text()).toContain('待删除分类')

    await modal.find('.modal-foot .btn.danger').trigger('click')
    await flushPromises()

    expect(mocks.deleteIndicator).toHaveBeenCalledWith(99)
    expect(mocks.toast).toHaveBeenCalledWith('分类「待删除分类」已删除')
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

    const setupText = wrapper.find('.modal').text()
    expect(setupText).not.toContain('数据来源')
    expect(setupText).not.toContain('本地材料仅用于本次试提取')
    expect(setupText).not.toContain('试提取结果不写入正式指标值')

    await findButton(wrapper, '开始试提取').trigger('click')
    await flushPromises()

    expect(mocks.testIndicator).toHaveBeenCalledWith(11, expect.objectContaining({ projectCode: '3401002026001' }))
    expect(wrapper.find('.modal').text()).toContain('45,300')
    expect(wrapper.find('.modal').text()).toContain('0.96')
    expect(wrapper.find('.modal').text()).toContain('本项目总投资 45,300 万元')
  })

  it('支持上传本地材料并调用文件试提取接口', async () => {
    const wrapper = mountPage()
    await flushPromises()

    await findButton(wrapper, '试提取').trigger('click')
    await flushPromises()

    const fileInput = wrapper.find('input[type="file"]')
    const file = new File(['项目名称：本地材料提取值'], '本地实施方案.txt', { type: 'text/plain' })
    Object.defineProperty(fileInput.element, 'files', { value: [file], configurable: true })
    await fileInput.trigger('change')

    expect(wrapper.find('.modal').text()).toContain('本地实施方案.txt')
    expect(mocks.testIndicatorFile).not.toHaveBeenCalled()

    await findButton(wrapper, '开始试提取').trigger('click')
    await flushPromises()

    expect(mocks.testIndicatorFile).toHaveBeenCalledTimes(1)
    expect(mocks.testIndicatorFile).toHaveBeenCalledWith(11, file)
    expect(mocks.testIndicator).not.toHaveBeenCalled()
    expect(wrapper.find('.modal').text()).toContain('本地材料提取值')
    expect(wrapper.find('.modal').text()).toContain('本地上传材料已解析')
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

  it('下载真实指标导入模板文件', async () => {
    const clickSpy = vi.spyOn(HTMLAnchorElement.prototype, 'click').mockImplementation(() => {})
    const wrapper = mountPage()
    await flushPromises()

    await findButton(wrapper, '导入').trigger('click')
    await findButton(wrapper, '下载模板').trigger('click')
    await flushPromises()

    expect(mocks.downloadIndicatorTemplate).toHaveBeenCalledTimes(1)
    expect(clickSpy).toHaveBeenCalled()
    clickSpy.mockRestore()
    expect(globalThis.URL.createObjectURL).toHaveBeenCalled()
    expect(globalThis.URL.revokeObjectURL).toHaveBeenCalledWith('blob:indicator-template')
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

    expect(wrapper.findAll('.imp-ix')).toHaveLength(0)
    expect(wrapper.find('.imp-file').classes()).not.toContain('selected')

    const fileInput = wrapper.find('.imp-file input[type="file"]')
    Object.defineProperty(fileInput.element, 'files', {
      value: [new File(['demo'], '指标导入模板.xlsx')],
      configurable: true
    })
    await fileInput.trigger('change')

    expect(wrapper.find('.imp-file').classes()).toContain('selected')
    expect(wrapper.find('.imp-file-meta b').text()).toBe('指标导入模板.xlsx')
    expect(findButton(wrapper, '解析预览').exists()).toBe(true)

    await findButton(wrapper, '解析预览').trigger('click')
    await flushPromises()

    expect(wrapper.text()).toContain('IMPL-A09')
    expect(wrapper.text()).toContain('与现有指标重名')
    expect(wrapper.find('.imp-stats').text()).toContain('读取行数')
    expect(findButton(wrapper, '确认导入（1）').exists()).toBe(true)

    await findButton(wrapper, '确认导入').trigger('click')
    await flushPromises()

    expect(mocks.confirmIndicatorImport).toHaveBeenCalledWith(expect.arrayContaining([
      expect.objectContaining({ name: '绩效目标表完整性', status: 'OK' })
    ]))
  })

  it('导入弹窗支持拖拽选择、移除文件和格式校验', async () => {
    const wrapper = mountPage()
    await flushPromises()

    await findButton(wrapper, '导入').trigger('click')

    await wrapper.find('.imp-file').trigger('drop', {
      dataTransfer: { files: [new File(['demo'], '指标导入模板.xlsx')] }
    })
    await flushPromises()

    expect(wrapper.find('.imp-file').classes()).toContain('selected')
    expect(wrapper.find('.imp-file-meta b').text()).toBe('指标导入模板.xlsx')

    await wrapper.find('.imp-file-remove').trigger('click')
    expect(wrapper.find('.imp-file').classes()).not.toContain('selected')
    expect(wrapper.find('.imp-upload-text').exists()).toBe(true)

    const invalidInput = wrapper.find('.imp-file input[type="file"]')
    Object.defineProperty(invalidInput.element, 'files', {
      value: [new File(['demo'], '指标.txt')],
      configurable: true
    })
    await invalidInput.trigger('change')

    expect(mocks.toast).toHaveBeenCalledWith('仅支持 .xlsx / .xls 格式文件', 'warn')
    expect(wrapper.find('.imp-file').classes()).not.toContain('selected')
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
