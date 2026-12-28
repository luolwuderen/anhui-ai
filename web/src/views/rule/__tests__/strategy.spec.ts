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
        analysisTypes: 'COMPLETENESS',
        fundField: 'MUNICIPAL',
        projectTypes: null,
        status: 'EFFECTIVE'
      },
      rules: [
        { id: 6, code: 'R-2026-012', name: '项目总投资一致性校验', analysisType: 'COMPLETENESS', ruleType: 'CODE', status: 'EFFECTIVE' },
        { id: 8, code: 'R-2026-018', name: '本息覆盖倍数合规校验', analysisType: 'COMPLETENESS', ruleType: 'CODE', status: 'EFFECTIVE' }
      ]
    }
  ]
}

const tree = {
  groups: [
    {
      analysisType: 'RATIONALITY',
      rules: [
        { id: 6, code: 'R-2026-012', name: '项目总投资一致性校验', analysisType: 'RATIONALITY', ruleType: 'CODE', status: 'EFFECTIVE' },
        { id: 8, code: 'R-2026-018', name: '本息覆盖倍数合规校验', analysisType: 'FEASIBILITY', ruleType: 'CODE', status: 'EFFECTIVE' }
      ]
    }
  ]
}

const dictMap = {
  rule_analysis_type: [
    { code: 'COMPLETENESS', name: '完整性' },
    { code: 'NECESSITY', name: '必要性' },
    { code: 'FEASIBILITY', name: '可行性' },
    { code: 'MATURITY', name: '成熟度' },
    { code: 'ECONOMY', name: '经济性' },
    { code: 'RATIONALITY', name: '合理性' },
    { code: 'COMPLIANCE', name: '合规性' }
  ],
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
  it('策略列表不展示关联规则列，但保留关联规则统计', async () => {
    const wrapper = mountPage()
    await flushPromises()

    expect(wrapper.text()).toContain('跨文档关键数值一致性')
    const headers = wrapper.findAll('thead th').map((header) => header.text())
    expect(headers).not.toContain('关联规则')
    expect(wrapper.find('.rl-chips').exists()).toBe(false)
    expect(wrapper.text()).not.toContain('未关联规则')
    expect(wrapper.text()).toContain('共 1 条策略')
    expect(wrapper.text()).toContain('关联规则 2 条')
  })

  it('查看弹窗按分析类型分组展示规则，并支持展开收起', async () => {
    const wrapper = mountPage()
    await flushPromises()

    const viewLink = wrapper.findAll('a').find((link) => link.text() === '查看')
    await viewLink!.trigger('click')
    await flushPromises()

    const modal = wrapper.find('.strategy-detail-modal')
    expect(modal.exists()).toBe(true)
    expect(modal.find('.sd-rules-total').text()).toContain('2')
    expect(modal.find('.sd-group-name').text()).toBe('完整性')
    expect(modal.find('.sd-group-count').text()).toBe('2')
    expect(modal.text()).toContain('R-2026-012')
    expect(modal.text()).toContain('项目总投资一致性校验')
    expect(modal.text()).not.toContain('项目类型')
    expect(modal.findAll('.sd-close-btn').map((button) => button.text())).toEqual(['关闭', '关闭'])

    const groupBody = modal.find('.sd-group-body')
    expect(groupBody.attributes('style') || '').not.toContain('display: none')

    await modal.findAll('.sd-expand-actions a')[1].trigger('click')
    await wrapper.vm.$nextTick()
    expect(groupBody.attributes('style') || '').toContain('display: none')
    expect(modal.find('.sd-group-arrow').text()).toBe('▸')

    await modal.findAll('.sd-expand-actions a')[0].trigger('click')
    await wrapper.vm.$nextTick()
    expect(groupBody.attributes('style') || '').not.toContain('display: none')
    expect(modal.find('.sd-group-arrow').text()).toBe('▾')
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
