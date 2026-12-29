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
  testIndicator: vi.fn(),
  testIndicatorFile: vi.fn(),
  polishIndicatorPrompt: vi.fn(),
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
  testIndicator: mocks.testIndicator,
  testIndicatorFile: mocks.testIndicatorFile,
  polishIndicatorPrompt: mocks.polishIndicatorPrompt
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
  mocks.polishIndicatorPrompt.mockResolvedValue('请提取实施方案中项目名称为建设项目的全称，并注明材料出处。')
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
  it('渲染分类树、状态筛选并默认选中首个指标', async () => {
    const wrapper = mountPage()
    await flushPromises()

    expect(wrapper.findAll('.tree-node.l1')).toHaveLength(2)
    expect(wrapper.findAll('.tree-node.l2')).toHaveLength(3)
    expect(wrapper.find('.tree-node.l2.sel').text()).toContain('项目名称')
    expect(wrapper.find('.indicator-tree-list').exists()).toBe(true)
    expect(wrapper.find('.tree-root-node').exists()).toBe(false)
    expect(wrapper.find('.rule-batch-entry').exists()).toBe(false)
    expect(wrapper.findAll('.cat-del')).toHaveLength(0)
    expect(wrapper.findAll('.tree-resizer')).toHaveLength(1)
    expect(wrapper.find('select').text()).toContain('全部分类')
    const statusSelect = wrapper.findAll('select').find((item: any) => item.text().includes('全部状态'))
    expect(statusSelect).toBeTruthy()
    expect(statusSelect!.text()).toContain('停用')
    expect(wrapper.text()).not.toContain('末级指标')
    expect(wrapper.text()).not.toContain('导入')
    expect(wrapper.text()).not.toContain('评测报告')
    // 指标状态已从配置表单移除，由保存草稿/保存配置控制状态流转
    expect(wrapper.findAll('label').some((label: any) => label.text().includes('指标状态'))).toBe(false)
    const codeInput = wrapper.find('.field input')
    expect((codeInput.element as HTMLInputElement).value).toBe('IMPL-A01')
    expect(codeInput.attributes('disabled')).toBeDefined()
  })

  it('默认全局展开，底部按钮可切换全局收起/展开', async () => {
    const wrapper = mountPage()
    await flushPromises()

    expect(wrapper.findAll('.tree-node.l2')).toHaveLength(3)
    const toggle = wrapper.find('.toggle-all-link')
    expect(toggle.text()).toBe('收起')

    await toggle.trigger('click')
    expect(wrapper.findAll('.tree-node.l2')).toHaveLength(0)
    expect(toggle.text()).toBe('展开')

    await toggle.trigger('click')
    expect(wrapper.findAll('.tree-node.l2')).toHaveLength(3)
    expect(toggle.text()).toBe('收起')
  })

  it('按状态筛选过滤分类树并隐藏空分类', async () => {
    const wrapper = mountPage()
    await flushPromises()

    const statusSelect = wrapper.findAll('select').find((item: any) => item.text().includes('全部状态'))
    await statusSelect!.setValue('DISABLED')
    await flushPromises()

    expect(wrapper.findAll('.tree-node.l1')).toHaveLength(1)
    expect(wrapper.findAll('.tree-node.l2')).toHaveLength(1)
    expect(wrapper.find('.tree-node.l2').text()).toContain('本息覆盖倍数')
  })

  it('批量操作在标题区切换为启用/停用/删除/完成并支持多选停用', async () => {
    const wrapper = mountPage()
    await flushPromises()

    await wrapper.find('.t-batch-tg').trigger('click')
    expect(wrapper.find('.t-batch-tg').exists()).toBe(false)
    const batchButtons = wrapper.findAll('.batch-actions button')
    expect(batchButtons.map((item: any) => item.text())).toEqual(['启用', '停用', '删除', '完成'])
    expect(wrapper.findAll('.t-chk').length).toBeGreaterThan(0)

    const enabledLeaf = wrapper
      .findAll('.tree-node.l2')
      .find((node: any) => node.text().includes('项目名称'))
    await enabledLeaf!.trigger('click')
    const disableButton = wrapper
      .findAll('.batch-actions button')
      .find((item: any) => item.text() === '停用')
    await disableButton!.trigger('click')
    await flushPromises()
    expect(mocks.updateIndicatorStatus).toHaveBeenCalledWith(11, 'DISABLED')
    expect(wrapper.find('.batch-actions').exists()).toBe(true)

    await wrapper.find('.batch-actions .tb-done').trigger('click')
    expect(wrapper.find('.t-batch-tg').exists()).toBe(true)
  })

  it('批量删除跳过启用指标，仅删除停用或草稿指标', async () => {
    mocks.deleteIndicator.mockResolvedValue(undefined)
    const wrapper = mountPage()
    await flushPromises()

    await wrapper.find('.t-batch-tg').trigger('click')
    const enabledLeaf = wrapper
      .findAll('.tree-node.l2')
      .find((node: any) => node.text().includes('项目名称'))
    const disabledLeaf = wrapper
      .findAll('.tree-node.l2')
      .find((node: any) => node.text().includes('本息覆盖倍数'))
    await enabledLeaf!.trigger('click')
    await disabledLeaf!.trigger('click')
    const deleteButton = wrapper
      .findAll('.batch-actions button')
      .find((item: any) => item.text() === '删除')
    await deleteButton!.trigger('click')
    await flushPromises()

    expect(mocks.deleteIndicator).toHaveBeenCalledTimes(1)
    expect(mocks.deleteIndicator).toHaveBeenCalledWith(21)
    expect(mocks.toast).toHaveBeenCalledWith(expect.stringContaining('启用中跳过 1 项'))
  })

  it('删除查询出的指标后清空查询条件并重新查询全部', async () => {
    mocks.deleteIndicator.mockResolvedValue(undefined)
    const wrapper = mountPage()
    await flushPromises()

    const search = wrapper.find('input.search')
    await search.setValue('项目名称')
    await search.trigger('keydown.enter')
    await flushPromises()

    await wrapper.find('.t-batch-tg').trigger('click')
    const disabledLeaf = wrapper
      .findAll('.tree-node.l2')
      .find((node: any) => node.text().includes('本息覆盖倍数'))
    await disabledLeaf!.trigger('click')
    const deleteButton = wrapper
      .findAll('.batch-actions button')
      .find((item: any) => item.text() === '删除')
    await deleteButton!.trigger('click')
    await flushPromises()

    expect((search.element as HTMLInputElement).value).toBe('')
    expect(mocks.fetchIndicatorTree).toHaveBeenLastCalledWith({ category: undefined, keyword: undefined })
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
    // 试提取仅大模型提取方式展示，SQL 提取不显示该按钮
    expect(wrapper.findAll('.ind-ops button').some((button: any) => button.text() === '试提取')).toBe(false)
  })

  it('片段提取方式默认知识库检索并兼容历史中文值', async () => {
    const legacyItem = { ...groups[0].items[0], fragmentMode: '知识库检索' }
    const emptyItem = { ...groups[0].items[1], id: 12, name: '项目收入描述', fragmentMode: undefined }
    mocks.fetchIndicatorTree.mockResolvedValueOnce({
      ...tree,
      groups: [{ ...groups[0], items: [legacyItem, emptyItem] }]
    })
    const wrapper = mountPage()
    await flushPromises()

    const findFragmentSelect = () => {
      const fragmentField = wrapper.findAll('.field').find((field) =>
        field.find('label').text().includes('片段提取方式')
      )
      expect(fragmentField).toBeTruthy()
      return fragmentField!.find('select').element as HTMLSelectElement
    }
    // 历史中文名称“知识库检索”应映射到字典编码 KB
    expect(findFragmentSelect().value).toBe('KB')

    // 空值同样默认知识库检索
    const emptyLeaf = wrapper
      .findAll('.tree-node.l2')
      .find((node: any) => node.text().includes('项目收入描述'))
    await emptyLeaf!.trigger('click')
    expect(findFragmentSelect().value).toBe('KB')

    await findButton(wrapper, '保存配置').trigger('click')
    await flushPromises()
    expect(mocks.updateIndicator).toHaveBeenCalledWith(12, expect.objectContaining({ fragmentMode: 'KB' }))
  })

  it('大模型提取配置隐藏 API-KEY 类型，提取方式不提供未选择项', async () => {
    const wrapper = mountPage()
    await flushPromises()

    const labels = wrapper.findAll('.field label').map((label: any) => label.text())
    expect(labels.some((text: string) => text.includes('API-KEY'))).toBe(false)

    const extractField = wrapper.findAll('.field').find((field) =>
      field.find('label').text().includes('提取方式')
    )
    const options = extractField!.findAll('select option').map((option: any) => ({
      value: option.attributes('value'),
      text: option.text()
    }))
    expect(options).toEqual([
      { value: 'LLM', text: '大模型提取' },
      { value: 'SQL', text: 'SQL提取' }
    ])
  })

  it('草稿指标不展示启用停用操作，保存草稿以草稿状态提交', async () => {
    const draftItem = { ...groups[0].items[0], status: 'DRAFT' }
    mocks.fetchIndicatorTree.mockResolvedValueOnce({
      ...tree,
      groups: [{ ...groups[0], items: [draftItem] }]
    })
    const wrapper = mountPage()
    await flushPromises()

    const buttonTexts = wrapper.findAll('.ind-ops button').map((button: any) => button.text())
    expect(buttonTexts).not.toContain('停用')
    expect(buttonTexts).not.toContain('启用')
    expect(buttonTexts).toContain('保存草稿')
    expect(buttonTexts).toContain('保存配置')

    await findButton(wrapper, '保存草稿').trigger('click')
    await flushPromises()
    expect(mocks.updateIndicator).toHaveBeenCalledWith(11, expect.objectContaining({ status: 'DRAFT' }))
    expect(mocks.toast).toHaveBeenCalledWith(expect.stringContaining('草稿'))
  })

  it('停用状态的指标展示启用按钮', async () => {
    const wrapper = mountPage()
    await flushPromises()

    const disabledLeaf = wrapper
      .findAll('.tree-node.l2')
      .find((node: any) => node.text().includes('本息覆盖倍数'))
    await disabledLeaf!.trigger('click')
    const buttonTexts = wrapper.findAll('.ind-ops button').map((button: any) => button.text())
    expect(buttonTexts).toContain('启用')
    expect(buttonTexts).not.toContain('停用')
  })

  it('模糊查询输入时不请求，按回车后才携带关键字查询', async () => {
    const wrapper = mountPage()
    await flushPromises()
    mocks.fetchIndicatorTree.mockClear()

    const search = wrapper.find('input.search')
    await search.setValue('收入')
    await flushPromises()
    expect(mocks.fetchIndicatorTree).not.toHaveBeenCalled()

    await search.trigger('keydown.enter')
    await flushPromises()
    expect(mocks.fetchIndicatorTree).toHaveBeenLastCalledWith({ category: undefined, keyword: '收入' })
  })

  it('清空搜索框后立即重新查询全部指标', async () => {
    const wrapper = mountPage()
    await flushPromises()

    const search = wrapper.find('input.search')
    await search.setValue('收入')
    await search.trigger('keydown.enter')
    await flushPromises()
    mocks.fetchIndicatorTree.mockClear()

    await search.setValue('')
    await flushPromises()

    expect(mocks.fetchIndicatorTree).toHaveBeenCalledWith({ category: undefined, keyword: undefined })
  })

  it('保存配置提交当前指标表单并默认启用', async () => {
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

  it('试提取弹窗支持上传文件，底部提供提取和关闭按钮', async () => {
    const wrapper = mountPage()
    await flushPromises()

    await findButton(wrapper, '试提取').trigger('click')
    await flushPromises()

    const setupText = wrapper.find('.modal').text()
    expect(setupText).not.toContain('数据来源')
    expect(setupText).not.toContain('本地材料仅用于本次试提取')
    expect(setupText).not.toContain('试提取结果不写入正式指标值')
    expect(wrapper.findAll('.modal-foot button').map((button: any) => button.text())).toEqual(['关闭', '提取'])
    expect(setupText).toContain('基于片段提取项目名称')

    await wrapper.find('.modal-foot .btn.primary').trigger('click')
    await flushPromises()
    expect(mocks.toast).toHaveBeenCalledWith('请上传本地材料', 'warn')
    expect(mocks.testIndicatorFile).not.toHaveBeenCalled()
  })

  it('上传材料点击提取后调用模型并用独立弹窗展示指标与原文片段', async () => {
    const wrapper = mountPage()
    await flushPromises()

    // 修改页面上的 AI 指标提取提示词，验证未保存的提取词也会作为提取词传给模型
    const promptField = wrapper.findAll('.field').find((field) =>
      field.find('label').text().includes('AI 指标提取提示词')
    )
    await promptField!.find('textarea').setValue('自定义提取词：读取材料中的项目名称')

    await findButton(wrapper, '试提取').trigger('click')
    await flushPromises()

    const fileInput = wrapper.find('input[type="file"]')
    const file = new File(['项目名称：本地材料提取值'], '本地实施方案.txt', { type: 'text/plain' })
    Object.defineProperty(fileInput.element, 'files', { value: [file], configurable: true })
    await fileInput.trigger('change')

    expect(wrapper.find('.modal').text()).toContain('本地实施方案.txt')
    expect(mocks.testIndicatorFile).not.toHaveBeenCalled()

    await wrapper.find('.modal-foot .btn.primary').trigger('click')
    await flushPromises()

    expect(mocks.testIndicatorFile).toHaveBeenCalledTimes(1)
    expect(mocks.testIndicatorFile).toHaveBeenCalledWith(11, file, '自定义提取词：读取材料中的项目名称')
    expect(mocks.testIndicator).not.toHaveBeenCalled()
    const resultText = wrapper.find('.modal').text()
    expect(resultText).toContain('试提取结果')
    expect(resultText).toContain('项目名称')
    expect(resultText).toContain('本地材料提取值')
    expect(resultText).toContain('项目名称：本地材料提取值')
    // 结果弹窗不展示置信度和底部小字说明
    expect(resultText).not.toContain('置信度')
    expect(resultText).not.toContain('0.91')
    expect(resultText).not.toContain('本地上传材料已解析')
  })

  it('试提取模型失败时提示失败并保留上传弹窗，不展示结果弹窗', async () => {
    const wrapper = mountPage()
    await flushPromises()

    await findButton(wrapper, '试提取').trigger('click')
    await flushPromises()
    const fileInput = wrapper.find('input[type="file"]')
    const file = new File(['项目名称：本地材料提取值'], '本地实施方案.txt', { type: 'text/plain' })
    Object.defineProperty(fileInput.element, 'files', { value: [file], configurable: true })
    await fileInput.trigger('change')
    mocks.testIndicatorFile.mockRejectedValueOnce(new Error('试提取失败：未接入模型通道'))

    await wrapper.find('.modal-foot .btn.primary').trigger('click')
    await flushPromises()

    expect(mocks.toast).toHaveBeenCalledWith('试提取失败：未接入模型通道', 'err')
    expect(wrapper.findAll('.modal')).toHaveLength(1)
    expect(wrapper.find('.modal').text()).toContain('上传本地材料')
    expect(wrapper.find('.modal').text()).not.toContain('试提取结果')
  })

  it('AI 美化支持空内容生成并可直接撤销回空内容', async () => {
    const wrapper = mountPage()
    await flushPromises()

    const promptField = wrapper.findAll('.field').find((field) =>
      field.find('label').text().includes('AI 指标提取提示词')
    )
    await promptField!.find('textarea').setValue('')
    await findButton(wrapper, 'AI美化').trigger('click')
    await flushPromises()

    expect(mocks.polishIndicatorPrompt).toHaveBeenCalledWith(11, {
      promptExtract: '',
      name: '项目名称',
      fragmentMode: 'KB'
    })
    expect((promptField!.find('textarea').element as HTMLTextAreaElement).value)
      .toBe('请提取实施方案中项目名称为建设项目的全称，并注明材料出处。')
    expect(mocks.updateIndicator).not.toHaveBeenCalled()

    await findButton(wrapper, '撤销').trigger('click')
    expect((promptField!.find('textarea').element as HTMLTextAreaElement).value).toBe('')
    expect(mocks.toast).toHaveBeenCalledWith('已撤销 AI 美化')
  })

  it('AI 美化已有提示词后回填并保留失败原文', async () => {
    const wrapper = mountPage()
    await flushPromises()

    const promptField = wrapper.findAll('.field').find((field) =>
      field.find('label').text().includes('AI 指标提取提示词')
    )
    const original = '基于片段提取项目名称'
    expect((promptField!.find('textarea').element as HTMLTextAreaElement).value).toBe(original)

    await findButton(wrapper, 'AI美化').trigger('click')
    await flushPromises()
    expect((promptField!.find('textarea').element as HTMLTextAreaElement).value)
      .toBe('请提取实施方案中项目名称为建设项目的全称，并注明材料出处。')

    await findButton(wrapper, '撤销').trigger('click')
    expect((promptField!.find('textarea').element as HTMLTextAreaElement).value).toBe(original)

    mocks.polishIndicatorPrompt.mockRejectedValueOnce(new Error('AI 美化失败：模型服务不可用'))
    await findButton(wrapper, 'AI美化').trigger('click')
    await flushPromises()
    expect(mocks.toast).toHaveBeenCalledWith('AI 美化失败：模型服务不可用', 'err')
    expect((promptField!.find('textarea').element as HTMLTextAreaElement).value).toBe(original)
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

})
