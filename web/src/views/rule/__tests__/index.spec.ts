import { flushPromises, mount } from '@vue/test-utils'
import { createPinia, setActivePinia } from 'pinia'
import { beforeEach, describe, expect, it, vi } from 'vitest'
import { useUserStore } from '@/stores/user'

const elementMocks = vi.hoisted(() => ({
  confirm: vi.fn()
}))

vi.mock('element-plus', () => ({
  ElMessageBox: { confirm: elementMocks.confirm }
}))

const mocks = vi.hoisted(() => ({
  fetchRuleTree: vi.fn(),
  fetchRuleDetail: vi.fn(),
  fetchIndicatorOptions: vi.fn(),
  createRule: vi.fn(),
  createRuleCategory: vi.fn(),
  updateRule: vi.fn(),
  updateRuleCategory: vi.fn(),
  updateRuleStatus: vi.fn(),
  deleteRule: vi.fn(),
  deleteRuleCategory: vi.fn(),
  testRuleExpression: vi.fn(),
  runAiRule: vi.fn(),
  fetchRuleCases: vi.fn(),
  fetchRuleHistory: vi.fn(),
  createRuleCase: vi.fn(),
  updateRuleCase: vi.fn(),
  deleteRuleCase: vi.fn(),
  runRuleCases: vi.fn(),
  runAllRuleCases: vi.fn(),
  fetchDicts: vi.fn(),
  toast: vi.fn()
}))

vi.mock('@/api/rule', () => ({
  fetchRuleTree: mocks.fetchRuleTree,
  fetchRuleDetail: mocks.fetchRuleDetail,
  createRule: mocks.createRule,
  createRuleCategory: mocks.createRuleCategory,
  updateRule: mocks.updateRule,
  updateRuleCategory: mocks.updateRuleCategory,
  updateRuleStatus: mocks.updateRuleStatus,
  deleteRule: mocks.deleteRule,
  deleteRuleCategory: mocks.deleteRuleCategory,
  testRuleExpression: mocks.testRuleExpression,
  runAiRule: mocks.runAiRule,
  fetchRuleCases: mocks.fetchRuleCases,
  fetchRuleHistory: mocks.fetchRuleHistory,
  createRuleCase: mocks.createRuleCase,
  updateRuleCase: mocks.updateRuleCase,
  deleteRuleCase: mocks.deleteRuleCase,
  runRuleCases: mocks.runRuleCases,
  runAllRuleCases: mocks.runAllRuleCases
}))
vi.mock('@/api/indicator', () => ({ fetchIndicatorOptions: mocks.fetchIndicatorOptions }))
vi.mock('@/api/system', () => ({ fetchDicts: mocks.fetchDicts }))
vi.mock('@/utils/feedback', () => ({ toast: mocks.toast }))

import RulePage from '@/views/rule/index.vue'

const tree = {
  total: 2,
  effective: 1,
  disabled: 0,
  draft: 1,
  archived: 0,
  categories: [
    { id: 10, parentId: 0, code: 'CONSISTENCY', name: '一致性评审规则', sortNo: 20, ruleCount: 2 }
  ],
  groups: [
    {
      analysisType: 'RATIONALITY',
      total: 2,
      effective: 1,
      disabled: 0,
      draft: 1,
      archived: 0,
      rules: [
        { id: 6, code: 'R-2026-012', name: '项目总投资金额是否一致', l2: '总投资是否一致', analysisType: 'RATIONALITY', categoryId: 10, ruleType: 'CODE', status: 'EFFECTIVE', isKey: 0 },
        { id: 10, code: 'R-2026-067', name: '本次发行金额一致性校验', l2: '本次发行金额', analysisType: 'RATIONALITY', categoryId: 10, ruleType: 'CODE', status: 'DRAFT', isKey: 0 }
      ]
    }
  ]
}

const detail = {
  rule: {
    id: 6,
    code: 'R-2026-012',
    name: '项目总投资一致性校验',
    analysisType: 'RATIONALITY',
    categoryId: 10,
    ruleType: 'CODE',
    l1: '项目一致性',
    l2: '总投资是否一致',
    content: '比对三份材料的项目总投资',
    description: '取值须一致',
    owner: '李晨霞',
    isKey: 0,
    status: 'EFFECTIVE',
    versionNo: 'V2.1',
    expression: 'SIMILAR(IMPL-A04@SFA, IMPL-A04@CPB, 0)',
    exprTested: 1,
    updateTime: '2026-12-10T10:00:00',
    updatedBy: '王工'
  },
  sealItems: [],
  ocrItems: [],
  cases: []
}

const dictMap = {
  rule_type: [
    { code: 'CODE', name: '代码逻辑' },
    { code: 'AI', name: 'AI 智能体' },
    { code: 'SEAL', name: '印章识别' }
  ],
  rule_status: [
    { code: 'DRAFT', name: '草稿' },
    { code: 'EFFECTIVE', name: '生效' },
    { code: 'DISABLED', name: '停用' },
    { code: 'ARCHIVED', name: '归档' }
  ],
  rule_analysis_type: [
    { code: 'COMPLETENESS', name: '完整性' },
    { code: 'NECESSITY', name: '必要性' },
    { code: 'FEASIBILITY', name: '可行性' },
    { code: 'MATURITY', name: '成熟度' },
    { code: 'ECONOMY', name: '经济性' },
    { code: 'RATIONALITY', name: '合理性' },
    { code: 'COMPLIANCE', name: '合规性' }
  ],
  rule_case_type: [{ code: 'POSITIVE', name: '正向' }],
  rule_seal_type: [{ code: 'BAR_UNIT', name: '单位公章' }],
  rule_seal_doc: [{ code: 'IMPL', name: '项目实施方案' }],
  rule_var_doc: [
    { code: 'SFA', name: '实施方案' },
    { code: 'CPB', name: '财评报告' }
  ],
  project_type: [{ code: 'NEW', name: '新建项目' }],
  fund_field: [{ code: 'MUNICIPAL', name: '市政和产业园区基础设施' }],
  rule_conclusion: [
    { code: 'PASS', name: '建议通过' },
    { code: 'FAIL', name: '建议不通过' },
    { code: 'INSUFFICIENT', name: '依据不足' }
  ]
}

const mountPage = (perms = ['rule:history']) => {
  const pinia = createPinia()
  setActivePinia(pinia)
  useUserStore().perms = perms
  return mount(RulePage, {
    global: {
      plugins: [pinia],
      directives: { perm: () => undefined }
    }
  })
}

function findButton(wrapper: any, text: string) {
  const button = wrapper.findAll('button').find((item: any) => item.text().replace(/\s/g, '').includes(text))
  if (!button) {
    throw new Error(`button not found: ${text}`)
  }
  return button
}

beforeEach(() => {
  Object.values(mocks).forEach((mock) => mock.mockReset())
  elementMocks.confirm.mockReset()
  elementMocks.confirm.mockResolvedValue('confirm')
  mocks.fetchRuleTree.mockResolvedValue(tree)
  mocks.fetchRuleDetail.mockResolvedValue(detail)
  mocks.fetchDicts.mockResolvedValue(dictMap)
  mocks.fetchIndicatorOptions.mockResolvedValue([
    { id: 1, code: 'IMPL-A04', name: '项目总投资', category: 'IMPL' },
    { id: 2, code: 'FIN-B10', name: '本息覆盖倍数', category: 'FIN' }
  ])
  mocks.fetchRuleCases.mockResolvedValue([])
  mocks.fetchRuleHistory.mockResolvedValue([])
  mocks.updateRule.mockResolvedValue({})
  mocks.testRuleExpression.mockResolvedValue({
    passed: true,
    conclusion: 'PASS',
    message: '判定通过：表达式结果为真',
    durationMs: 3
  })
  localStorage.clear()
  localStorage.setItem('rule-sample-R-2026-012', JSON.stringify({ 'IMPL-A04@SFA': '45300' }))
})

describe('评审规则定义页', () => {
  it('渲染规则分类树并默认选中首条规则', async () => {
    const wrapper = mountPage()
    await flushPromises()

    expect(wrapper.find('.tree-root-node').text()).toContain('全部规则')
    expect(wrapper.find('.tree-root-node .count').text()).toBe('2')
    expect(wrapper.findAll('.tree-node.l1')).toHaveLength(1)
    expect(wrapper.findAll('.tree-node.l2')).toHaveLength(2)
    expect(wrapper.find('.tree-node.l2.sel').text()).toContain('R-2026-012')
    expect(wrapper.text()).toContain('共 2 条')
    expect((wrapper.find('textarea.ex-ta').element as HTMLTextAreaElement).value).toContain('IMPL-A04@SFA')
  })

  it('分类树右边界可拖拽调整宽度并记忆', async () => {
    const wrapper = mountPage()
    await flushPromises()

    const split = wrapper.find('.rule-split')
    const resizer = wrapper.find('.tree-resizer')
    expect(split.attributes('style')).toContain('312px')
    expect(resizer.attributes('role')).toBe('separator')
    expect(resizer.attributes('aria-orientation')).toBe('vertical')

    resizer.element.dispatchEvent(new MouseEvent('mousedown', { bubbles: true, clientX: 300 }))
    window.dispatchEvent(new MouseEvent('mousemove', { clientX: 388 }))
    await wrapper.vm.$nextTick()

    expect(split.attributes('style')).toContain('400px')
    expect(document.body.classList.contains('rule-tree-resizing')).toBe(true)

    window.dispatchEvent(new MouseEvent('mouseup'))
    await wrapper.vm.$nextTick()

    expect(localStorage.getItem('rule-definition.tree-width')).toBe('400')
    expect(document.body.classList.contains('rule-tree-resizing')).toBe(false)
  })

  it('分类树拖拽宽度限制在允许区间，并支持键盘微调', async () => {
    localStorage.setItem('rule-definition.tree-width', '240')
    const wrapper = mountPage()
    await flushPromises()

    const split = wrapper.find('.rule-split')
    const resizer = wrapper.find('.tree-resizer')
    expect(split.attributes('style')).toContain('260px')

    await resizer.trigger('keydown', { key: 'ArrowRight' })
    expect(split.attributes('style')).toContain('276px')
    expect(localStorage.getItem('rule-definition.tree-width')).toBe('276')

    resizer.element.dispatchEvent(new MouseEvent('mousedown', { bubbles: true, clientX: 0 }))
    window.dispatchEvent(new MouseEvent('mousemove', { clientX: 5000 }))
    await wrapper.vm.$nextTick()
    window.dispatchEvent(new MouseEvent('mouseup'))
    await wrapper.vm.$nextTick()

    expect(split.attributes('style')).toContain('560px')
  })

  it('批量操作入口默认隐藏勾选框，进入批量模式后展示', async () => {
    const wrapper = mountPage(['rule:status'])
    await flushPromises()

    const entry = wrapper.find('.rule-batch-entry')
    expect(entry.exists()).toBe(true)
    expect(entry.text()).toBe('批量操作')
    expect(wrapper.findAll('.rule-chk')).toHaveLength(0)

    await entry.trigger('click')

    expect(entry.text()).toBe('完成')
    expect(wrapper.findAll('.rule-chk')).toHaveLength(2)
  })

  it('规则用例按钮移除，更新信息作为修改记录超链接', async () => {
    const wrapper = mountPage()
    await flushPromises()

    const buttons = wrapper.findAll('button').map((item) => item.text().replace(/\s/g, ''))
    expect(buttons.some((text) => text.includes('查看修改记录'))).toBe(false)
    expect(buttons.some((text) => text.includes('规则用例'))).toBe(false)

    const historyLink = wrapper.find('a.ind-log-link')
    expect(historyLink.exists()).toBe(true)
    expect(historyLink.text()).toContain('最近更新')
    expect(historyLink.attributes('title')).toBe('查看变更详情')

    await historyLink.trigger('click')
    await flushPromises()

    expect(mocks.fetchRuleHistory).toHaveBeenCalledWith(6)
    expect(wrapper.find('.modal-head').text()).toContain('规则修改记录')
  })

  it('无修改记录权限时仅显示更新信息文本，不展示超链接', async () => {
    const wrapper = mountPage([])
    await flushPromises()

    expect(wrapper.find('a.ind-log-link').exists()).toBe(false)
    expect(wrapper.find('.ind-log-inline').text()).toContain('最近更新')
  })

  it('一级分类删除入口：含规则时先提示清空，不调删除接口', async () => {
    const wrapper = mountPage()
    await flushPromises()

    const action = wrapper.find('.rule-cat-del')
    expect(action.exists()).toBe(true)
    expect(action.text()).toBe('×')
    expect(action.attributes('aria-label')).toContain('不可删除')
    expect(action.classes()).toContain('is-blocked')
    await action.trigger('click')
    await flushPromises()

    expect(mocks.toast).toHaveBeenCalledWith(
      expect.stringContaining('子分类或规则'),
      'warn'
    )
    expect(elementMocks.confirm).not.toHaveBeenCalled()
    expect(mocks.deleteRuleCategory).not.toHaveBeenCalled()
  })

  it('空的一级分类确认后调用分类删除接口', async () => {
    const emptyCategory = {
      id: 11,
      parentId: 0,
      code: 'CUSTOM_EMPTY',
      name: '待删除规则分类',
      sortNo: 30,
      ruleCount: 0
    }
    mocks.fetchRuleTree.mockResolvedValueOnce({
      ...tree,
      categories: [...tree.categories, emptyCategory]
    })
    mocks.deleteRuleCategory.mockResolvedValueOnce(undefined)

    const wrapper = mountPage()
    await flushPromises()

    const node = wrapper.findAll('.tree-node.l1').find((item) => item.text().includes('待删除规则分类'))
    expect(node).toBeTruthy()
    const action = node!.find('.rule-cat-del')
    expect(action.classes()).not.toContain('is-blocked')
    await action.trigger('click')
    await flushPromises()

    expect(elementMocks.confirm).toHaveBeenCalledTimes(1)
    expect(mocks.deleteRuleCategory).toHaveBeenCalledWith(11)
    expect(mocks.toast).toHaveBeenCalledWith('规则分类已删除')
  })

  it('执行表达式测试后展示测试结论与耗时', async () => {
    const wrapper = mountPage()
    await flushPromises()

    await findButton(wrapper, '执行测试').trigger('click')
    await flushPromises()

    expect(mocks.testRuleExpression).toHaveBeenCalledWith({
      expression: detail.rule.expression,
      sampleData: { 'IMPL-A04@SFA': '45300' }
    })
    expect(wrapper.find('.rule-test-result').text()).toContain('测试通过')
    expect(wrapper.find('.rule-test-result').text()).toContain('3 ms')
  })

  it('保存配置携带规则字段与样例数据', async () => {
    const wrapper = mountPage()
    await flushPromises()

    await findButton(wrapper, '保存配置').trigger('click')
    await flushPromises()

    expect(mocks.updateRule).toHaveBeenCalledTimes(1)
    const [id, payload] = mocks.updateRule.mock.calls[0]
    expect(id).toBe(6)
    expect(payload.ruleType).toBe('CODE')
    expect(payload.expression).toBe(detail.rule.expression)
    expect(payload.categoryId).toBe(10)
    expect(payload.analysisType).toBe('RATIONALITY')
    expect(payload.content).toBe(detail.rule.content)
    expect(payload.sampleData).toEqual({ 'IMPL-A04@SFA': '45300' })
  })

  it('新增规则菜单支持进入具体规则新建态并自动生成编号', async () => {
    const wrapper = mountPage()
    await flushPromises()

    await findButton(wrapper, '新增规则').trigger('click')
    const ruleAction = wrapper.findAll('.rule-add-menu a').find((item) => item.text().includes('新增具体规则'))
    expect(ruleAction).toBeTruthy()
    await ruleAction!.trigger('click')
    await flushPromises()

    expect(wrapper.text()).toContain('新建规则')
    const codeInput = wrapper.findAll('input').find((input: any) => (input.element as HTMLInputElement).value.startsWith('R-2026-'))
    expect(codeInput).toBeTruthy()
  })

  it('停用生效规则调用状态接口', async () => {
    mocks.updateRuleStatus.mockResolvedValue({})
    const wrapper = mountPage()
    await flushPromises()

    await findButton(wrapper, '停用').trigger('click')
    await flushPromises()

    expect(mocks.updateRuleStatus).toHaveBeenCalledWith(6, 'DISABLED')
  })

  it('按文档分类展示规则名称，基础表单仅展示原型字段', async () => {
    const wrapper = mountPage()
    await flushPromises()

    const categoryNode = wrapper.findAll('.tree-node.l1').find((node) => node.text().includes('一致性评审规则'))
    expect(categoryNode).toBeTruthy()
    expect(categoryNode!.text()).toContain('2')
    expect(wrapper.findAll('.tree-node.l2')).toHaveLength(2)
    expect(wrapper.find('.tree-node.l2').text()).toContain('项目总投资金额是否一致')
    expect(wrapper.text()).not.toContain('评审维度')

    const labels = wrapper.findAll('.rule-base-grid > .field > label:first-child').map((item) => item.text())
    expect(labels).toEqual([
      '规则名称 *',
      '规则编码 *',
      '规则实现方式 *',
      '状态',
      '是否关键项'
    ])
    expect(wrapper.find('.rule-key-box').text()).toContain('标记为关键项')
    const baseFormText = wrapper.find('.rule-base-grid').text()
    expect(baseFormText).not.toContain('规则唯一编号')
    expect(baseFormText).not.toContain('分析类型')
    expect(baseFormText).not.toContain('规则分类')
    expect(wrapper.find('.rule-desc-field').text()).not.toContain('评审内容')
  })

  it('去掉“分类管理”和独立“分类”按钮，仅保留统一新增入口', async () => {
    const wrapper = mountPage()
    await flushPromises()

    expect(wrapper.text()).not.toContain('分类管理')
    const categoryButtons = wrapper.findAll('button').filter((item) =>
      item.text().replace(/\s/g, '') === '＋分类'
    )
    expect(categoryButtons).toHaveLength(0)
    expect(findButton(wrapper, '新增规则').exists()).toBe(true)
  })

  it('统一新增入口可新增一级规则分类', async () => {
    mocks.createRuleCategory.mockResolvedValue({ id: 11 })
    const wrapper = mountPage()
    await flushPromises()

    await findButton(wrapper, '新增规则').trigger('click')
    const categoryAction = wrapper.findAll('.rule-add-menu a').find((item) => item.text().includes('新增分类'))
    expect(categoryAction).toBeTruthy()
    await categoryAction!.trigger('click')

    const dialog = wrapper.find('.rule-cat-modal')
    expect(dialog.exists()).toBe(true)
    await dialog.find('input').setValue('专项债收入类')
    const saveButton = dialog.findAll('button').find((item) => item.text().includes('保存分类'))
    await saveButton!.trigger('click')
    await flushPromises()

    expect(mocks.createRuleCategory).toHaveBeenCalledWith({
      parentId: 0,
      name: '专项债收入类'
    })
    expect(mocks.fetchRuleTree).toHaveBeenCalled()
    expect(wrapper.find('.rule-cat-modal').exists()).toBe(false)
  })

  it('新增分类时可选择已有上级，创建多级分类', async () => {
    mocks.createRuleCategory.mockResolvedValue({ id: 12 })
    const wrapper = mountPage()
    await flushPromises()

    await findButton(wrapper, '新增规则').trigger('click')
    const categoryAction = wrapper.findAll('.rule-add-menu a').find((item) => item.text().includes('新增分类'))
    await categoryAction!.trigger('click')

    const dialog = wrapper.find('.rule-cat-modal')
    await dialog.find('input').setValue('二级审核要点')
    await dialog.find('select').setValue('10')
    const saveButton = dialog.findAll('button').find((item) => item.text().includes('保存分类'))
    await saveButton!.trigger('click')
    await flushPromises()

    expect(mocks.createRuleCategory).toHaveBeenCalledWith({
      parentId: 10,
      name: '二级审核要点'
    })
  })
})
