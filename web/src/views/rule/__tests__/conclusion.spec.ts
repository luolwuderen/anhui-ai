import { flushPromises, mount } from '@vue/test-utils'
import { beforeEach, describe, expect, it, vi } from 'vitest'

const mocks = vi.hoisted(() => ({
  fetchConclusionConfig: vi.fn(),
  saveConclusionConfig: vi.fn(),
  previewConclusion: vi.fn(),
  fetchDicts: vi.fn(),
  toast: vi.fn(),
  confirm: vi.fn()
}))

vi.mock('@/api/rule', () => ({
  fetchConclusionConfig: mocks.fetchConclusionConfig,
  saveConclusionConfig: mocks.saveConclusionConfig,
  previewConclusion: mocks.previewConclusion
}))
vi.mock('@/api/system', () => ({ fetchDicts: mocks.fetchDicts }))
vi.mock('@/utils/feedback', () => ({ toast: mocks.toast }))
vi.mock('element-plus', () => ({
  ElMessageBox: { confirm: mocks.confirm }
}))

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
      showFlag: 1,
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
      showFlag: 1,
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
  mocks.confirm.mockResolvedValue('confirm')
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
    expect(wrapper.find('.con-elem-title').text()).toBe('结论状态')
    expect(wrapper.find('.con-elem-title-line .tag.green').text()).toBe('启用')
    expect(wrapper.findAll('.con-elem-action').map((button) => button.text())).toEqual(['停用', '删除要素'])
  })

  it('文本要素主区域展示 AI 提示词，基础信息折叠收纳', async () => {
    const textElem = {
      id: 2,
      scope: 'ITEM',
      code: 'BASIS',
      name: '判定依据',
      elemType: 'TEXT',
      required: 0,
      description: '可回溯依据',
      prompt: '请输出判定依据',
      textTemplate: '',
      showFlag: 1,
      sortNo: 2,
      status: 'EFFECTIVE',
      items: []
    }
    mocks.fetchConclusionConfig.mockResolvedValueOnce({
      ...config,
      elems: [textElem, ...config.elems]
    })
    const wrapper = mountPage()
    await flushPromises()

    await wrapper.findAll('.con-elem-item')[0].trigger('click')
    expect(wrapper.find('.con-elem-prompt label').text()).toBe('AI 提示词')
    expect((wrapper.find('.con-elem-prompt textarea').element as HTMLTextAreaElement).value).toBe('请输出判定依据')
    expect(wrapper.find('.con-elem-meta').exists()).toBe(true)
    expect(wrapper.find('.con-elem-meta summary').text()).toBe('基础信息')
  })

  it('停用要素后状态与展示标记随配置保存', async () => {
    const wrapper = mountPage()
    await flushPromises()

    const toggleButton = wrapper.findAll('.con-elem-action')[0]
    expect(toggleButton.text()).toBe('停用')
    await toggleButton.trigger('click')
    await flushPromises()
    expect(wrapper.findAll('.con-elem-action')[0].text()).toBe('启用')

    const saveButton = wrapper.findAll('button').find((button) => button.text().includes('保存配置'))
    await saveButton!.trigger('click')
    await flushPromises()

    const payload = mocks.saveConclusionConfig.mock.calls[0][0]
    const elem = payload.elems.find((item: any) => item.code === 'RESULT')
    expect(elem).toMatchObject({ status: 'DISABLED', showFlag: 0 })
  })

  it('确认删除要素后从集合移除并随保存提交', async () => {
    const wrapper = mountPage()
    await flushPromises()

    await wrapper.findAll('.con-elem-action')[1].trigger('click')
    await flushPromises()

    expect(mocks.confirm).toHaveBeenCalledWith(
      expect.stringContaining('删除要素「结论状态」'),
      '删除结论要素',
      expect.any(Object)
    )
    expect(wrapper.findAll('.con-elem-item')).toHaveLength(0)

    const saveButton = wrapper.findAll('button').find((button) => button.text().includes('保存配置'))
    await saveButton!.trigger('click')
    await flushPromises()

    const payload = mocks.saveConclusionConfig.mock.calls[0][0]
    expect(payload.elems.filter((elem: any) => elem.scope === 'ITEM')).toHaveLength(0)
    expect(payload.elems.some((elem: any) => elem.code === 'PRES')).toBe(true)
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
