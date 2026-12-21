import { flushPromises, mount } from '@vue/test-utils'
import { beforeEach, describe, expect, it, vi } from 'vitest'

const mocks = vi.hoisted(() => ({
  fetchRuleTree: vi.fn(),
  fetchRuleDetail: vi.fn(),
  fetchIndicatorOptions: vi.fn(),
  createRule: vi.fn(),
  updateRule: vi.fn(),
  updateRuleStatus: vi.fn(),
  deleteRule: vi.fn(),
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
  updateRule: mocks.updateRule,
  updateRuleStatus: mocks.updateRuleStatus,
  deleteRule: mocks.deleteRule,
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
  groups: [
    {
      analysisType: 'CONSISTENCY',
      total: 2,
      effective: 1,
      disabled: 0,
      draft: 1,
      archived: 0,
      rules: [
        { id: 6, code: 'R-2026-012', name: '项目总投资一致性校验', l2: '总投资是否一致', analysisType: 'CONSISTENCY', ruleType: 'CODE', status: 'EFFECTIVE', isKey: 0 },
        { id: 10, code: 'R-2026-067', name: '本次发行金额一致性校验', l2: '本次发行金额', analysisType: 'CONSISTENCY', ruleType: 'CODE', status: 'DRAFT', isKey: 0 }
      ]
    }
  ]
}

const detail = {
  rule: {
    id: 6,
    code: 'R-2026-012',
    name: '项目总投资一致性校验',
    analysisType: 'CONSISTENCY',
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
    { code: 'CONSISTENCY', name: '一致性' },
    { code: 'COMPLIANCE', name: '合规性' },
    { code: 'RATIONALITY', name: '合理性' }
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

const mountPage = () => mount(RulePage, { global: { directives: { perm: () => undefined } } })

function findButton(wrapper: any, text: string) {
  const button = wrapper.findAll('button').find((item: any) => item.text().replace(/\s/g, '').includes(text))
  if (!button) {
    throw new Error(`button not found: ${text}`)
  }
  return button
}

beforeEach(() => {
  Object.values(mocks).forEach((mock) => mock.mockReset())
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

    expect(wrapper.findAll('.tree-node.l1')).toHaveLength(1)
    expect(wrapper.findAll('.tree-node.l2')).toHaveLength(2)
    expect(wrapper.find('.tree-node.l2.sel').text()).toContain('R-2026-012')
    expect(wrapper.text()).toContain('共 2 条')
    expect((wrapper.find('textarea.ex-ta').element as HTMLTextAreaElement).value).toContain('IMPL-A04@SFA')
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
    expect(payload.sampleData).toEqual({ 'IMPL-A04@SFA': '45300' })
  })

  it('新增规则时自动生成规则编号并切换为新建态', async () => {
    const wrapper = mountPage()
    await flushPromises()

    await findButton(wrapper, '新增规则').trigger('click')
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
})
