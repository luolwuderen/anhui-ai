import { flushPromises, mount } from '@vue/test-utils'
import { beforeEach, describe, expect, it, vi } from 'vitest'

const mocks = vi.hoisted(() => ({
  fetchStrategyPage: vi.fn(),
  fetchRuleTree: vi.fn(),
  fetchRuleOptions: vi.fn(),
  createStrategy: vi.fn(),
  updateStrategy: vi.fn(),
  updateStrategyStatus: vi.fn(),
  deleteStrategy: vi.fn(),
  resolveStrategyRules: vi.fn(),
  excludeProjectRule: vi.fn(),
  restoreProjectRule: vi.fn(),
  fetchDicts: vi.fn(),
  toast: vi.fn()
}))

vi.mock('@/api/rule', () => ({
  fetchStrategyPage: mocks.fetchStrategyPage,
  fetchRuleTree: mocks.fetchRuleTree,
  fetchRuleOptions: mocks.fetchRuleOptions,
  createStrategy: mocks.createStrategy,
  updateStrategy: mocks.updateStrategy,
  updateStrategyStatus: mocks.updateStrategyStatus,
  deleteStrategy: mocks.deleteStrategy,
  resolveStrategyRules: mocks.resolveStrategyRules,
  excludeProjectRule: mocks.excludeProjectRule,
  restoreProjectRule: mocks.restoreProjectRule
}))
vi.mock('@/api/system', () => ({ fetchDicts: mocks.fetchDicts }))
vi.mock('@/utils/feedback', () => ({ toast: mocks.toast }))

import StrategyPage from '@/views/rule/strategy.vue'

const pageResult = {
  total: 1,
  records: [
    {
      strategy: {
        id: 1,
        name: '跨文档关键数值一致性',
        analysisTypes: 'CONSISTENCY',
        fundField: 'MUNICIPAL',
        projectTypes: null,
        status: 'EFFECTIVE'
      },
      rules: [
        { id: 6, code: 'R-2026-012', name: '项目总投资一致性校验', ruleType: 'CODE', status: 'EFFECTIVE' },
        { id: 8, code: 'R-2026-018', name: '本息覆盖倍数合规校验', ruleType: 'CODE', status: 'EFFECTIVE' }
      ]
    }
  ]
}

const tree = {
  groups: [
    {
      analysisType: 'CONSISTENCY',
      rules: [
        { id: 6, code: 'R-2026-012', name: '项目总投资一致性校验', analysisType: 'CONSISTENCY', ruleType: 'CODE', status: 'EFFECTIVE' },
        { id: 8, code: 'R-2026-018', name: '本息覆盖倍数合规校验', analysisType: 'CONSISTENCY', ruleType: 'CODE', status: 'EFFECTIVE' }
      ]
    }
  ]
}

const dictMap = {
  rule_analysis_type: [{ code: 'CONSISTENCY', name: '一致性' }],
  project_type: [{ code: 'NEW', name: '新建项目' }],
  fund_field: [{ code: 'MUNICIPAL', name: '市政和产业园区基础设施' }],
  rule_status: [
    { code: 'EFFECTIVE', name: '生效' },
    { code: 'DISABLED', name: '停用' }
  ],
  rule_type: [{ code: 'CODE', name: '代码逻辑' }]
}

const mountPage = () => mount(StrategyPage, { global: { directives: { perm: () => undefined } } })

function findButton(wrapper: any, text: string) {
  const button = wrapper.findAll('button').find((item: any) => item.text().replace(/\s/g, '').includes(text))
  if (!button) {
    throw new Error(`button not found: ${text}`)
  }
  return button
}

beforeEach(() => {
  Object.values(mocks).forEach((mock) => mock.mockReset())
  mocks.fetchStrategyPage.mockResolvedValue(pageResult)
  mocks.fetchRuleTree.mockResolvedValue(tree)
  mocks.fetchDicts.mockResolvedValue(dictMap)
  mocks.resolveStrategyRules.mockResolvedValue({
    projectType: 'NEW',
    fundField: 'MUNICIPAL',
    strategyNames: ['跨文档关键数值一致性'],
    rules: [{ id: 6, code: 'R-2026-012', name: '项目总投资一致性校验', ruleType: 'CODE', status: 'EFFECTIVE' }],
    excluded: [
      {
        id: 1,
        ruleId: 8,
        ruleCode: 'R-2026-018',
        ruleName: '本息覆盖倍数合规校验',
        reason: '材料已线下确认',
        operator: '李晨霞',
        createTime: '2026-12-10T09:00:00'
      }
    ]
  })
})

describe('评审策略管理页', () => {
  it('渲染策略列表、关联规则与统计', async () => {
    const wrapper = mountPage()
    await flushPromises()

    expect(wrapper.text()).toContain('跨文档关键数值一致性')
    expect(wrapper.findAll('.rl-chip').map((chip) => chip.text())).toContain('R-2026-012')
    expect(wrapper.text()).toContain('共 1 条策略')
    expect(wrapper.text()).toContain('关联规则 2 条')
  })

  it('停用策略调用状态接口并刷新列表', async () => {
    mocks.updateStrategyStatus.mockResolvedValue({})
    const wrapper = mountPage()
    await flushPromises()

    const stopLink = wrapper.findAll('a').find((link) => link.text() === '停用')
    await stopLink!.trigger('click')
    await flushPromises()

    expect(mocks.updateStrategyStatus).toHaveBeenCalledWith(1, 'DISABLED')
  })

  it('解析项目适用规则并展示临时取消留痕', async () => {
    const wrapper = mountPage()
    await flushPromises()

    await findButton(wrapper, '解析适用规则').trigger('click')
    await flushPromises()

    expect(mocks.resolveStrategyRules).toHaveBeenCalledWith({
      projectType: undefined,
      fundField: undefined,
      projectId: undefined
    })
    const resolve = wrapper.find('.rule-resolve')
    expect(resolve.text()).toContain('命中策略')
    expect(resolve.text()).toContain('R-2026-012')
    expect(resolve.text()).toContain('R-2026-018')
    expect(resolve.text()).toContain('材料已线下确认')
  })

  it('新增策略缺少关联规则时给出提示且不提交', async () => {
    const wrapper = mountPage()
    await flushPromises()

    await findButton(wrapper, '新增策略').trigger('click')
    await flushPromises()
    const nameInput = wrapper.find('.modal input')
    await nameInput.setValue('测试策略')
    const submit = wrapper.findAll('.modal .modal-foot button').find((button) => button.text().includes('新增策略'))
    await submit!.trigger('click')
    await flushPromises()

    expect(mocks.createStrategy).not.toHaveBeenCalled()
    expect(mocks.toast).toHaveBeenCalledWith('请至少关联一条规则', 'err')
  })
})
