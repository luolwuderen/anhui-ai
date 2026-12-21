import { flushPromises, mount } from '@vue/test-utils'
import { beforeEach, describe, expect, it, vi } from 'vitest'

const mocks = vi.hoisted(() => ({
  fetchConclusionConfig: vi.fn(),
  saveConclusionConfig: vi.fn(),
  previewConclusion: vi.fn(),
  fetchDicts: vi.fn(),
  toast: vi.fn()
}))

vi.mock('@/api/rule', () => ({
  fetchConclusionConfig: mocks.fetchConclusionConfig,
  saveConclusionConfig: mocks.saveConclusionConfig,
  previewConclusion: mocks.previewConclusion
}))
vi.mock('@/api/system', () => ({ fetchDicts: mocks.fetchDicts }))
vi.mock('@/utils/feedback', () => ({ toast: mocks.toast }))

import ConclusionPage from '@/views/rule/conclusion.vue'

const config = {
  elems: [
    {
      id: 1,
      scope: 'ITEM',
      code: 'RESULT',
      name: '结论状态',
      elemType: 'ENUM',
      required: 1,
      description: '审核项结论取值',
      sortNo: 1,
      status: 'EFFECTIVE',
      items: [
        { code: 'P-01', name: '建议通过', color: 'GREEN', basis: '未发现差异', isBackup: 0, status: 'EFFECTIVE' },
        { code: 'P-02', name: '建议不通过', color: 'RED', basis: '存在实质差异', isBackup: 0, status: 'EFFECTIVE' },
        { code: 'P-03', name: '依据不足', color: 'AMBER', basis: '材料缺失', isBackup: 0, status: 'EFFECTIVE' }
      ]
    },
    {
      id: 7,
      scope: 'PROJECT',
      code: 'PRES',
      name: '项目结论取值',
      elemType: 'ENUM',
      required: 1,
      sortNo: 1,
      status: 'EFFECTIVE',
      items: [
        { code: 'PC-01', name: '建议通过', color: 'GREEN', isBackup: 1, status: 'EFFECTIVE' },
        { code: 'PC-02', name: '建议不通过', color: 'RED', isBackup: 0, status: 'EFFECTIVE' },
        { code: 'PC-03', name: '依据不足', color: 'AMBER', isBackup: 0, status: 'EFFECTIVE' }
      ]
    }
  ],
  projectRules: [
    { id: 1, condsJson: '[{"field":"fail_cnt","op":"GE","value":1}]', joinType: 'AND', conclusion: 'PC-02', isBackup: 0, enabled: 1, sortNo: 1 },
    { id: 3, condsJson: '[]', joinType: 'AND', conclusion: 'PC-01', isBackup: 1, enabled: 1, sortNo: 99 }
  ],
  riskRules: [{ id: 1, op: 'GE', threshold: 3, riskLevel: 'HIGH', enabled: 1, sortNo: 1 }],
  riskBackup: 'LOW',
  keyRuleCodes: ['R-2026-021']
}

const dictMap = {
  rule_conclusion_elem: [
    { code: 'ENUM', name: '枚举' },
    { code: 'TEXT', name: '文本' },
    { code: 'SWITCH', name: '开关' }
  ],
  rule_conclusion_color: [
    { code: 'RED', name: '红', remark: 'red' },
    { code: 'GREEN', name: '绿', remark: 'green' },
    { code: 'AMBER', name: '琥珀', remark: 'amber' }
  ],
  rule_condition_op: [
    { code: 'GE', name: '≥' },
    { code: 'EQ', name: '=' }
  ],
  rule_condition_join: [
    { code: 'AND', name: 'AND 且' },
    { code: 'OR', name: 'OR 或' }
  ],
  review_risk_level: [
    { code: 'LOW', name: '低风险' },
    { code: 'MID', name: '中风险' },
    { code: 'HIGH', name: '高风险' }
  ]
}

const mountPage = () => mount(ConclusionPage, { global: { directives: { perm: () => undefined } } })

beforeEach(() => {
  Object.values(mocks).forEach((mock) => mock.mockReset())
  mocks.fetchConclusionConfig.mockResolvedValue(config)
  mocks.fetchDicts.mockResolvedValue(dictMap)
  mocks.saveConclusionConfig.mockResolvedValue(config)
  mocks.previewConclusion.mockResolvedValue({
    projectConclusion: 'PC-02',
    conclusionName: '建议不通过',
    riskLevel: 'HIGH',
    riskLevelName: '高风险',
    matchedRule: '第 1 条判定规则',
    message: '通过 10 / 不通过 2 / 依据不足 0，关键规则不通过 3 条'
  })
})

describe('评审结论管理页', () => {
  it('渲染审核项结论要素与取值', async () => {
    const wrapper = mountPage()
    await flushPromises()

    expect(wrapper.findAll('.con-elem-item')).toHaveLength(1)
    expect(wrapper.text()).toContain('结论状态')
    expect(wrapper.findAll('.con-elem-main .rule-tb tbody tr')).toHaveLength(3)
    const values = wrapper.findAll('.con-elem-main .rule-tb tbody input').map((input) => (input.element as HTMLInputElement).value)
    expect(values).toContain('建议不通过')
  })

  it('切换到项目结论后展示判定规则与兜底说明', async () => {
    const wrapper = mountPage()
    await flushPromises()

    await wrapper.findAll('.con-type')[1].trigger('click')
    await flushPromises()

    expect(wrapper.text()).toContain('结论判定规则')
    expect(wrapper.text()).toContain('建议通过')
    expect(wrapper.text()).toContain('兜底结论')
  })

  it('保存配置时把条件序列化为 condsJson', async () => {
    const wrapper = mountPage()
    await flushPromises()

    const saveButton = wrapper.findAll('button').find((button) => button.text().includes('保存配置'))
    await saveButton!.trigger('click')
    await flushPromises()

    expect(mocks.saveConclusionConfig).toHaveBeenCalledTimes(1)
    const payload = mocks.saveConclusionConfig.mock.calls[0][0]
    const failRule = payload.projectRules.find((rule: any) => rule.conclusion === 'PC-02')
    expect(failRule.condsJson).toContain('fail_cnt')
    const backup = payload.projectRules.find((rule: any) => rule.isBackup === 1)
    expect(backup.condsJson).toBe('[]')
  })

  it('结论映射试算展示项目结论与风险等级', async () => {
    const wrapper = mountPage()
    await flushPromises()

    await wrapper.findAll('.con-type')[1].trigger('click')
    await flushPromises()
    const inputs = wrapper.findAll('.con-preview-body input')
    await inputs[1].setValue('2')
    await inputs[3].setValue('3')
    const previewButton = wrapper.findAll('button').find((button) => button.text().includes('试算'))
    await previewButton!.trigger('click')
    await flushPromises()

    expect(mocks.previewConclusion).toHaveBeenCalledWith({ passCnt: 0, failCnt: 2, naCnt: 0, keyFailCnt: 3 })
    expect(wrapper.text()).toContain('项目结论：建议不通过')
    expect(wrapper.text()).toContain('风险等级：高风险')
  })
})
